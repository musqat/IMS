package com.ims.counterparty.service;

import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * CounterpartyLinker는 파트너십이 수락될 때 양쪽 목록에 상대 줄 확보
 */
@Component
@RequiredArgsConstructor
public class CounterpartyLinker {

    private final CounterpartyRepository counterpartyRepository;

    /**
     * 주인 목록에 상대 회사 줄 확보
     * 연결된 줄 유지 → 회사명과 같은 이름의 연결 없는 줄에 연결 → 회사명으로 새 줄
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureLinked(User owner, User company) {
        if (counterpartyRepository.existsByOwnerIdAndLinkedUserId(owner.getId(), company.getId())) {
            return;
        }
        Optional<Counterparty> sameName =
                counterpartyRepository.findByOwnerIdAndName(owner.getId(), company.getCompanyName());
        if (sameName.isPresent() && sameName.get().getLinkedUser() == null) {
            sameName.get().linkTo(company);
            return;
        }
        counterpartyRepository.save(Counterparty.builder()
                .owner(owner)
                .name(sameName.isPresent() ? nameWithCode(company) : company.getCompanyName())
                .linkedUser(company)
                .build());
    }

    /** 회사명이 같은 다른 회사가 이미 그 이름을 쓸 때의 이름 */
    private String nameWithCode(User company) {
        return company.getCompanyName() + " (" + company.getCompanyCode() + ")";
    }
}
