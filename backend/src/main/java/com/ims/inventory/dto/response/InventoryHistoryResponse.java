package com.ims.inventory.dto.response;

import com.ims.counterparty.entity.Counterparty;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;

import java.time.LocalDateTime;

/**
 * @param counterpartyId   입고처 · 출고처. 없으면 null
 * @param counterpartyName 창고 소유자가 부르는 이름
 */
public record InventoryHistoryResponse(
        Long id,
        InventoryHistoryType type,
        int delta,
        String memo,
        LocalDateTime createdAt,
        Long counterpartyId,
        String counterpartyName
) {
    public static InventoryHistoryResponse from(InventoryHistory history) {
        Counterparty counterparty = history.getCounterparty();
        return new InventoryHistoryResponse(
                history.getId(),
                history.getType(),
                history.getDelta(),
                history.getMemo(),
                history.getCreatedAt(),
                counterparty == null ? null : counterparty.getId(),
                counterparty == null ? null : counterparty.getName()
        );
    }
}
