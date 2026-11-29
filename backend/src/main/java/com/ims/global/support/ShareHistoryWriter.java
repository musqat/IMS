package com.ims.global.support;

import com.ims.user.entity.User;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import com.ims.warehouse.entity.WarehouseShareHistory;
import com.ims.warehouse.entity.WarehouseShareHistory.ShareAction;
import com.ims.warehouse.repository.WarehouseShareHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공유 권한 이력 저장 공통 헬퍼
 * - 공유 서비스와 파트너십 해제의 공통 기록 경로
 */
@Component
@RequiredArgsConstructor
public class ShareHistoryWriter {

    private final WarehouseShareHistoryRepository warehouseShareHistoryRepository;

    /** 권한 변경 기록. 공유 설정을 바꾸는 트랜잭션 안에서만 호출 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Warehouse warehouse, User target, ShareAction action, SharePermission permission, User actor) {
        warehouseShareHistoryRepository.save(WarehouseShareHistory.builder()
                .warehouse(warehouse)
                .target(target)
                .action(action)
                .permission(permission)
                .actor(actor)
                .build());
    }
}
