package com.ims.counterparty.service;

import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.user.entity.User;
import com.ims.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * CounterpartyResolver는 입출고 요청의 상대를 창고 소유자 파트너 목록의 줄로 변환
 */
@Component
@RequiredArgsConstructor
public class CounterpartyResolver {

    private final CounterpartyRepository counterpartyRepository;

    /**
     * ID면 창고 소유자의 줄 조회, 이름이면 같은 이름의 줄을 찾고 없으면 등록
     * 둘 다 없으면 상대 없는 입출고
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Counterparty resolve(Warehouse warehouse, Long counterpartyId, String counterpartyName) {
        String name = counterpartyName == null ? "" : counterpartyName.trim();
        if (counterpartyId == null && name.isEmpty()) {
            return null;
        }
        if (counterpartyId != null && !name.isEmpty()) {
            throw new ImsException(ErrorCode.INVALID_COUNTERPARTY_CHOICE);
        }
        User owner = warehouse.getOwner();
        if (counterpartyId != null) {
            return counterpartyRepository.findByIdAndOwnerId(counterpartyId, owner.getId())
                    .orElseThrow(() -> new ImsException(ErrorCode.COUNTERPARTY_NOT_FOUND));
        }
        return counterpartyRepository.findByOwnerIdAndName(owner.getId(), name)
                .orElseGet(() -> counterpartyRepository.save(Counterparty.builder().owner(owner).name(name).build()));
    }
}
