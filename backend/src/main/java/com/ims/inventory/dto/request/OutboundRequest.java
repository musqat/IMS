package com.ims.inventory.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * @param counterpartyId   출고처. 창고 소유자 파트너 목록의 줄
 * @param counterpartyName 목록에 없는 출고처의 이름. ID와 함께 보낼 수 없음
 */
public record OutboundRequest(
        @Min(1) int quantity,
        String memo,
        Long counterpartyId,
        @Size(max = 100) String counterpartyName
) {
    /** 출고처 없는 출고 */
    public OutboundRequest(int quantity, String memo) {
        this(quantity, memo, null, null);
    }
}
