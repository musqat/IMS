package com.ims.counterparty.dto.response;

import com.ims.counterparty.entity.Counterparty;

/** 입출고 창의 입고처 · 출고처 선택지 */
public record CounterpartyOptionResponse(
        Long id,
        String name
) {
    public static CounterpartyOptionResponse from(Counterparty counterparty) {
        return new CounterpartyOptionResponse(counterparty.getId(), counterparty.getName());
    }
}
