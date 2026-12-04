package com.ims.inventory.dto.response;

/**
 * 파트너 하나의 기간 내 입고 · 출고 합계
 *
 * @param counterpartyId   상대 없이 기록한 입출고를 묶은 줄이면 null
 * @param counterpartyName 창고 소유자가 부르는 이름. 상대 없는 줄이면 null
 * @param inbound          입고 수량 합
 * @param outbound         출고 수량 합, 양수
 * @param count            입고 · 출고 건수
 */
public record CounterpartySummaryRow(
        Long counterpartyId,
        String counterpartyName,
        long inbound,
        long outbound,
        long count
) {}
