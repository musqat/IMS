package com.ims.counterparty.dto.response;

import com.ims.counterparty.entity.Counterparty;
import com.ims.user.entity.User;

/**
 * 파트너 목록의 한 줄
 *
 * @param linked            수락된 파트너십이 있는 연결됨 상태
 * @param linkedCompanyName 연결됨일 때만 값
 * @param linkedCompanyCode 연결됨일 때만 값
 * @param partnershipId     연결됨일 때만 값, 파트너십 해제에 사용
 */
public record CounterpartyResponse(
        Long id,
        String name,
        boolean linked,
        String linkedCompanyName,
        String linkedCompanyCode,
        Long partnershipId
) {
    public static CounterpartyResponse registered(Counterparty counterparty) {
        return new CounterpartyResponse(counterparty.getId(), counterparty.getName(), false, null, null, null);
    }

    public static CounterpartyResponse linked(Counterparty counterparty, Long partnershipId) {
        User company = counterparty.getLinkedUser();
        return new CounterpartyResponse(counterparty.getId(), counterparty.getName(), true,
                company.getCompanyName(), company.getCompanyCode(), partnershipId);
    }
}
