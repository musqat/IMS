package com.ims.counterparty.service;

import com.ims.counterparty.dto.response.CounterpartyOptionResponse;
import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.partnership.dto.request.InviteRequest;
import com.ims.partnership.dto.response.InviteResponse;
import com.ims.partnership.entity.Partnership;
import com.ims.partnership.entity.Partnership.PartnershipStatus;
import com.ims.partnership.repository.PartnershipRepository;
import com.ims.partnership.service.PartnershipService;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.service.WarehouseShareService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * CounterpartyService는 회사별 파트너 목록의 조회 · 등록 · 수정 · 삭제 담당
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CounterpartyService {

    private final CounterpartyRepository counterpartyRepository;
    private final PartnershipRepository partnershipRepository;
    private final UserRepository userRepository;
    private final PartnershipService partnershipService;
    private final InventoryHistoryRepository inventoryHistoryRepository;
    private final WarehouseShareService warehouseShareService;

    /** 내 목록. 연결 회사와 수락된 파트너십이 함께 있는 줄만 연결됨 */
    public List<CounterpartyResponse> getList(Long ownerId) {
        Map<Long, Long> partnershipIds = acceptedPartnershipIds(ownerId);
        return counterpartyRepository.findAllByOwnerIdOrderByNameAsc(ownerId).stream()
                .map(counterparty -> toResponse(counterparty, partnershipIds))
                .toList();
    }

    /** 입출고 창의 선택지. 쓰기 권한이 있는 창고의 소유자 목록 */
    public List<CounterpartyOptionResponse> getOptions(Long userId, Long warehouseId) {
        Warehouse warehouse = warehouseShareService.checkFullAccess(userId, warehouseId);
        return counterpartyRepository.findAllByOwnerIdOrderByNameAsc(warehouse.getOwner().getId()).stream()
                .map(CounterpartyOptionResponse::from)
                .toList();
    }

    /** 이름만으로 등록 */
    @Transactional
    public CounterpartyResponse create(Long ownerId, String name) {
        String trimmed = name.trim();
        if (counterpartyRepository.existsByOwnerIdAndName(ownerId, trimmed)) {
            throw new ImsException(ErrorCode.DUPLICATE_COUNTERPARTY_NAME);
        }
        Counterparty saved = counterpartyRepository.save(Counterparty.builder()
                .owner(userRepository.getReferenceById(ownerId))
                .name(trimmed)
                .build());
        return CounterpartyResponse.registered(saved);
    }

    /** 이름 수정. 연결 상태는 그대로 */
    @Transactional
    public CounterpartyResponse rename(Long ownerId, Long counterpartyId, String name) {
        Counterparty counterparty = getOwned(ownerId, counterpartyId);
        String trimmed = name.trim();
        if (!trimmed.equals(counterparty.getName())
                && counterpartyRepository.existsByOwnerIdAndName(ownerId, trimmed)) {
            throw new ImsException(ErrorCode.DUPLICATE_COUNTERPARTY_NAME);
        }
        counterparty.rename(trimmed);
        return toResponse(counterparty, acceptedPartnershipIds(ownerId));
    }

    /** 삭제. 연결됨 상태이거나 입출고 이력이 참조하면 거부 */
    @Transactional
    public void delete(Long ownerId, Long counterpartyId) {
        Counterparty counterparty = getOwned(ownerId, counterpartyId);
        if (isLinked(counterparty, acceptedPartnershipIds(ownerId))) {
            throw new ImsException(ErrorCode.COUNTERPARTY_LINKED);
        }
        if (inventoryHistoryRepository.existsByCounterpartyId(counterpartyId)) {
            throw new ImsException(ErrorCode.COUNTERPARTY_IN_USE);
        }
        counterpartyRepository.delete(counterparty);
    }

    /**
     * 등록만 줄에서 회사 코드로 연결 초대
     * 줄에 대상 회사를 먼저 적어 두어 수락 때 같은 줄이 연결됨 상태로 전환
     */
    @Transactional
    public InviteResponse inviteLink(Long ownerId, Long counterpartyId, String companyCode) {
        Counterparty counterparty = getOwned(ownerId, counterpartyId);
        User target = userRepository.findByCompanyCode(companyCode)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));
        if (target.getId().equals(ownerId)) {
            throw new ImsException(ErrorCode.SELF_INVITE);
        }
        if (isLinked(counterparty, acceptedPartnershipIds(ownerId))) {
            throw new ImsException(ErrorCode.COUNTERPARTY_ALREADY_LINKED);
        }
        Optional<Counterparty> holder = counterpartyRepository.findByOwnerIdAndLinkedUserId(ownerId, target.getId());
        if (holder.isPresent() && !holder.get().getId().equals(counterpartyId)) {
            throw new ImsException(ErrorCode.COUNTERPARTY_COMPANY_TAKEN);
        }
        counterparty.linkTo(target);
        return partnershipService.invite(ownerId, new InviteRequest(companyCode));
    }

    private Counterparty getOwned(Long ownerId, Long counterpartyId) {
        return counterpartyRepository.findByIdAndOwnerId(counterpartyId, ownerId)
                .orElseThrow(() -> new ImsException(ErrorCode.COUNTERPARTY_NOT_FOUND));
    }

    /** 수락된 파트너십의 상대 회사 ID → 파트너십 ID, 초대 방향 무관 */
    private Map<Long, Long> acceptedPartnershipIds(Long ownerId) {
        Map<Long, Long> ids = new HashMap<>();
        for (Partnership p : partnershipRepository.findAllByMainIdAndStatus(ownerId, PartnershipStatus.ACCEPTED)) {
            ids.put(p.getSub().getId(), p.getId());
        }
        for (Partnership p : partnershipRepository.findAllBySubIdAndStatus(ownerId, PartnershipStatus.ACCEPTED)) {
            ids.put(p.getMain().getId(), p.getId());
        }
        return ids;
    }

    private boolean isLinked(Counterparty counterparty, Map<Long, Long> partnershipIds) {
        return counterparty.getLinkedUser() != null
                && partnershipIds.containsKey(counterparty.getLinkedUser().getId());
    }

    private CounterpartyResponse toResponse(Counterparty counterparty, Map<Long, Long> partnershipIds) {
        if (!isLinked(counterparty, partnershipIds)) {
            return CounterpartyResponse.registered(counterparty);
        }
        return CounterpartyResponse.linked(counterparty, partnershipIds.get(counterparty.getLinkedUser().getId()));
    }
}
