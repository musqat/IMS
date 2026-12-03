package com.ims.inventory.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * @param counterpartyId   입고처. 창고 소유자 파트너 목록의 줄
 * @param counterpartyName 목록에 없는 입고처의 이름. ID와 함께 보낼 수 없음
 */
public record InboundRequest(
        @Min(1) int quantity,
        String memo,
        Long counterpartyId,
        @Size(max = 100) String counterpartyName
) {
    /** 입고처 없는 입고 */
    public InboundRequest(int quantity, String memo) {
        this(quantity, memo, null, null);
    }
}
