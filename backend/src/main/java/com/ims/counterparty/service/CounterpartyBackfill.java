package com.ims.counterparty.service;

import com.ims.partnership.entity.Partnership;
import com.ims.partnership.entity.Partnership.PartnershipStatus;
import com.ims.partnership.repository.PartnershipRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * CounterpartyBackfill은 파트너 목록이 생기기 전에 맺어진 파트너십의 상대 줄 채우기
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CounterpartyBackfill {

    private final PartnershipRepository partnershipRepository;
    private final CounterpartyLinker counterpartyLinker;

    /** 수락된 파트너십마다 양쪽 목록에 상대 줄 확보. 이미 있는 줄은 그대로 */
    @Transactional
    public void run() {
        List<Partnership> accepted = partnershipRepository.findAllByStatus(PartnershipStatus.ACCEPTED);
        for (Partnership partnership : accepted) {
            counterpartyLinker.ensureLinked(partnership.getMain(), partnership.getSub());
            counterpartyLinker.ensureLinked(partnership.getSub(), partnership.getMain());
        }
        log.info("[CounterpartyBackfill] 수락된 파트너십 {}건 확인", accepted.size());
    }
}
