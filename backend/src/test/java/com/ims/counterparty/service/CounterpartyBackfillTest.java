package com.ims.counterparty.service;

import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.config.JpaAuditingConfig;
import com.ims.global.support.ShareHistoryWriter;
import com.ims.partnership.entity.Partnership;
import com.ims.partnership.entity.Partnership.PartnershipStatus;
import com.ims.partnership.repository.PartnershipRepository;
import com.ims.partnership.service.PartnershipService;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.service.WarehouseShareService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import({JpaAuditingConfig.class, CounterpartyBackfill.class, CounterpartyLinker.class,
        CounterpartyService.class, PartnershipService.class, ShareHistoryWriter.class})
class CounterpartyBackfillTest {

    @Autowired
    private CounterpartyBackfill counterpartyBackfill;

    @Autowired
    private CounterpartyService counterpartyService;

    @Autowired
    private CounterpartyRepository counterpartyRepository;

    @Autowired
    private PartnershipRepository partnershipRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private WarehouseShareService warehouseShareService;

    private User a;
    private User b;
    private User c;

    @BeforeEach
    void setUp() {
        a = userRepository.save(User.builder()
                .email("a@test.com").password("pw").companyName("A사").companyCode("1000000001").build());
        b = userRepository.save(User.builder()
                .email("b@test.com").password("pw").companyName("B사").companyCode("2000000002").build());
        c = userRepository.save(User.builder()
                .email("c@test.com").password("pw").companyName("C사").companyCode("3000000003").build());
    }

    private void partnership(User main, User sub, PartnershipStatus status) {
        partnershipRepository.save(Partnership.builder().main(main).sub(sub).status(status).build());
    }

    @Test
    @DisplayName("수락된 파트너십 - 양쪽 목록에 상대가 연결됨, 수락 전 초대는 제외")
    void run_fillsAcceptedOnly() {
        // given
        partnership(a, b, PartnershipStatus.ACCEPTED);
        partnership(a, c, PartnershipStatus.PENDING);

        // when
        counterpartyBackfill.run();

        // then
        assertThat(counterpartyService.getList(a.getId()))
                .extracting(CounterpartyResponse::name, CounterpartyResponse::linked)
                .containsExactly(tuple("B사", true));
        assertThat(counterpartyService.getList(b.getId()))
                .extracting(CounterpartyResponse::name, CounterpartyResponse::linked)
                .containsExactly(tuple("A사", true));
        assertThat(counterpartyService.getList(c.getId())).isEmpty();
    }

    @Test
    @DisplayName("두 번 실행 - 줄 수 그대로")
    void run_twice_sameRows() {
        // given
        partnership(a, b, PartnershipStatus.ACCEPTED);
        counterpartyBackfill.run();
        long before = counterpartyRepository.count();

        // when
        counterpartyBackfill.run();

        // then
        assertThat(counterpartyRepository.count()).isEqualTo(before).isEqualTo(2);
    }
}
