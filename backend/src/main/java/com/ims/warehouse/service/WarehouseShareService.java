package com.ims.warehouse.service;

import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.support.DomainValidator;
import com.ims.global.support.ShareHistoryWriter;
import com.ims.partnership.service.PartnershipService;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.dto.request.ShareRequest;
import com.ims.warehouse.dto.response.WarehouseShareHistoryResponse;
import com.ims.warehouse.dto.response.WarehouseShareResponse;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare;
import com.ims.warehouse.entity.WarehouseShareHistory.ShareAction;
import com.ims.warehouse.repository.WarehouseRepository;
import com.ims.warehouse.repository.WarehouseShareHistoryRepository;
import com.ims.warehouse.repository.WarehouseShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WarehouseShareService {

    private final WarehouseShareRepository warehouseShareRepository;
    private final WarehouseRepository warehouseRepository;
    private final UserRepository userRepository;
    private final PartnershipService partnershipService;
    private final DomainValidator domainValidator;
    private final ShareHistoryWriter shareHistoryWriter;
    private final WarehouseShareHistoryRepository warehouseShareHistoryRepository;

    /**
     * 창고 공유 부여
     * - 창고 소유자 검증
     * - Partnership 관계 검증 (ACCEPTED 상태여야 함)
     * - 이미 공유된 경우 권한 업데이트, 아니면 신규 생성
     * - 권한이 바뀔 때만 이력 기록. 같은 권한 재부여는 변경 없음
     */
    @Transactional
    public WarehouseShareResponse share(Long userId, Long warehouseId, ShareRequest request) {
        Warehouse warehouse = domainValidator.getOwnedWarehouse(userId, warehouseId);
        User target = userRepository.findByCompanyCode(request.companyCode())
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));

        if (!partnershipService.isPartner(userId, target.getId())) {
            throw new ImsException(ErrorCode.NOT_PARTNER);
        }

        Optional<WarehouseShare> existing = warehouseShareRepository
                .findByWarehouseIdAndSharedWithId(warehouseId, target.getId());

        if (existing.isPresent()) {
            WarehouseShare share = existing.get();
            if (share.getPermission() == request.permission()) {
                return WarehouseShareResponse.from(share);
            }
            share.updatePermission(request.permission());
            shareHistoryWriter.record(warehouse, target, ShareAction.CHANGE, request.permission(), warehouse.getOwner());
            return WarehouseShareResponse.from(warehouseShareRepository.save(share));
        }

        WarehouseShare warehouseShare = WarehouseShare.builder()
                .warehouse(warehouse)
                .sharedWith(target)
                .permission(request.permission())
                .build();

        shareHistoryWriter.record(warehouse, target, ShareAction.GRANT, request.permission(), warehouse.getOwner());
        return WarehouseShareResponse.from(warehouseShareRepository.save(warehouseShare));
    }

    /**
     * 공유 권한 회수
     * - 창고 소유자 검증
     * - WarehouseShare 삭제
     */
    @Transactional
    public void revoke(Long userId, Long warehouseId, String companyCode) {
        Warehouse warehouse = domainValidator.getOwnedWarehouse(userId, warehouseId);

        User target = userRepository.findByCompanyCode(companyCode)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));

        WarehouseShare share = warehouseShareRepository
                .findByWarehouseIdAndSharedWithId(warehouseId, target.getId())
                .orElseThrow(() -> new ImsException(ErrorCode.WAREHOUSE_SHARE_NOT_FOUND));

        shareHistoryWriter.record(warehouse, target, ShareAction.REVOKE, share.getPermission(), warehouse.getOwner());
        warehouseShareRepository.delete(share);
    }

    /**
     * 창고의 현재 공유 목록
     * - 창고 소유자 전용. 회수할 대상을 고르는 화면이 읽음
     */
    public List<WarehouseShareResponse> getShares(Long userId, Long warehouseId) {
        domainValidator.getOwnedWarehouse(userId, warehouseId);
        return warehouseShareRepository.findAllByWarehouseId(warehouseId).stream()
                .map(WarehouseShareResponse::from)
                .toList();
    }

    /**
     * 공유 권한 변경 이력 (최근 50건)
     * - 창고 소유자 전용
     */
    public List<WarehouseShareHistoryResponse> getShareHistory(Long userId, Long warehouseId) {
        domainValidator.getOwnedWarehouse(userId, warehouseId);
        return warehouseShareHistoryRepository.findTop50ByWarehouseIdOrderByIdDesc(warehouseId).stream()
                .map(WarehouseShareHistoryResponse::from)
                .toList();
    }

    /**
     * 공유받은 창고 목록 조회
     * - sharedWithId 기준
     * - 소유자가 비활성화한 창고는 제외한다. 목록에 남으면 눌렀을 때 쓰기가 막혀 혼란스럽다
     */
    public List<WarehouseShareResponse> getSharedWarehouses(Long userId) {
        return warehouseShareRepository.findAllBySharedWithId(userId).stream()
                .filter(share -> share.getWarehouse().isActive())
                .map(WarehouseShareResponse::from)
                .toList();
    }

    /**
     * userId가 접근 가능한 창고 ID 목록 반환 (소유 + 공유받은 창고)
     * - ProductionService 등에서 복잡한 EXISTS 서브쿼리 대신 IN 절로 사용
     */
    public List<Long> getAccessibleWarehouseIds(Long userId) {
        List<Long> owned = warehouseRepository.findAllByOwnerIdAndActiveTrue(userId)
                .stream().map(Warehouse::getId).toList();
        List<Long> shared = warehouseShareRepository.findAllBySharedWithId(userId)
                .stream().map(WarehouseShare::getWarehouse)
                .filter(Warehouse::isActive)
                .map(Warehouse::getId).toList();
        return Stream.concat(owned.stream(), shared.stream()).distinct().toList();
    }

    /**
     * 창고 FULL 권한 검증 (다른 서비스에서 호출)
     * - 비활성 창고는 소유자도 거부. 입출고·생산이 일어나면 안 된다
     * - 소유자면 통과
     * - WarehouseShare에 FULL 권한 있으면 통과
     * - 없으면 접근 거부 예외
     */
    public Warehouse checkFullAccess(Long userId, Long warehouseId) {
        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new ImsException(ErrorCode.WAREHOUSE_NOT_FOUND));

        if (!warehouse.isActive()) {
            throw new ImsException(ErrorCode.WAREHOUSE_INACTIVE);
        }

        if (warehouse.getOwner().getId().equals(userId)) return warehouse;

        WarehouseShare share = warehouseShareRepository
                .findByWarehouseIdAndSharedWithId(warehouseId, userId)
                .orElseThrow(() -> new ImsException(ErrorCode.WAREHOUSE_ACCESS_DENIED));

        if (share.getPermission() != WarehouseShare.SharePermission.FULL) {
            throw new ImsException(ErrorCode.WAREHOUSE_ACCESS_DENIED);
        }
        return warehouse;
    }

    /**
     * 창고 조회 권한 검증 (다른 서비스에서 호출)
     * - 소유자면 통과
     * - WarehouseShare에 VIEW 또는 FULL 권한 있으면 통과
     * - 검증한 창고를 반환한다. 창고 이름이나 소유자가 필요한 후속 작업에서
     *   같은 창고를 다시 조회하지 않도록 하기 위함이다
     * - 비활성 창고도 통과시킨다. 목록에서 빠질 뿐 과거 이력은 계속 볼 수 있어야
     *   흐름 분석이 유지된다. 쓰기는 checkFullAccess가 막는다
     */
    public Warehouse checkViewAccess(Long userId, Long warehouseId) {
        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new ImsException(ErrorCode.WAREHOUSE_NOT_FOUND));

        if (warehouse.getOwner().getId().equals(userId)) return warehouse;

        warehouseShareRepository.findByWarehouseIdAndSharedWithId(warehouseId, userId)
                .orElseThrow(() -> new ImsException(ErrorCode.WAREHOUSE_ACCESS_DENIED));
        return warehouse;
    }

}
