package com.ims.counterparty.service;

import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.global.config.JpaAuditingConfig;
import com.ims.global.support.ShareHistoryWriter;
import com.ims.partnership.dto.request.InviteRequest;
import com.ims.partnership.dto.response.InviteResponse;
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
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 초대 · 수락 · 해제를 거치는 동안 파트너 목록의 줄과 상태가 어떻게 바뀌는지 실제 스키마에서 확인
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import({JpaAuditingConfig.class, PartnershipService.class, CounterpartyService.class,
        CounterpartyLinker.class, ShareHistoryWriter.class})
class CounterpartyLinkFlowTest {

    @Autowired
    private PartnershipService partnershipService;

    @Autowired
    private CounterpartyService counterpartyService;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private WarehouseShareService warehouseShareService;

    @Autowired
    private TestEntityManager em;

    private User a;
    private User b;

    @BeforeEach
    void setUp() {
        a = userRepository.save(User.builder()
                .email("a@test.com").password("pw").companyName("아이테크조립").companyCode("1000000001").build());
        b = userRepository.save(User.builder()
                .email("b@test.com").password("pw").companyName("비전전자(주)").companyCode("2000000002").build());
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("초대 수락 - 양쪽 목록에 상대가 회사명으로 연결됨")
    void accept_bothListsGetLinkedRow() {
        // given
        InviteResponse invite = partnershipService.invite(a.getId(), new InviteRequest(b.getCompanyCode()));

        // when
        partnershipService.acceptById(b.getId(), invite.partnershipId());
        flushAndClear();

        // then
        assertThat(counterpartyService.getList(a.getId()))
                .extracting(CounterpartyResponse::name, CounterpartyResponse::linked, CounterpartyResponse::partnershipId)
                .containsExactly(tuple("비전전자(주)", true, invite.partnershipId()));
        assertThat(counterpartyService.getList(b.getId()))
                .extracting(CounterpartyResponse::name, CounterpartyResponse::linked)
                .containsExactly(tuple("아이테크조립", true));
    }

    @Test
    @DisplayName("등록만 줄에서 연결 초대 → 수락 - 이름이 회사명과 달라도 같은 줄이 연결됨")
    void inviteLink_thenAccept_sameRowBecomesLinked() {
        // given
        CounterpartyResponse registered = counterpartyService.create(a.getId(), "비전전자");
        InviteResponse invite = counterpartyService.inviteLink(a.getId(), registered.id(), b.getCompanyCode());
        flushAndClear();
        assertThat(counterpartyService.getList(a.getId()))
                .extracting(CounterpartyResponse::linked).containsExactly(false);

        // when
        partnershipService.acceptById(b.getId(), invite.partnershipId());
        flushAndClear();

        // then
        List<CounterpartyResponse> list = counterpartyService.getList(a.getId());
        assertThat(list).hasSize(1);
        assertThat(list.get(0).id()).isEqualTo(registered.id());
        assertThat(list.get(0).name()).isEqualTo("비전전자");
        assertThat(list.get(0).linked()).isTrue();
        assertThat(list.get(0).linkedCompanyName()).isEqualTo("비전전자(주)");
    }

    @Test
    @DisplayName("회사명과 같은 이름으로 등록해 둔 줄 - 수락 때 그 줄이 연결됨")
    void accept_sameNameRegisteredRow_linked() {
        // given
        CounterpartyResponse registered = counterpartyService.create(a.getId(), "비전전자(주)");
        InviteResponse invite = partnershipService.invite(a.getId(), new InviteRequest(b.getCompanyCode()));

        // when
        partnershipService.acceptById(b.getId(), invite.partnershipId());
        flushAndClear();

        // then
        List<CounterpartyResponse> list = counterpartyService.getList(a.getId());
        assertThat(list).hasSize(1);
        assertThat(list.get(0).id()).isEqualTo(registered.id());
        assertThat(list.get(0).linked()).isTrue();
    }

    @Test
    @DisplayName("파트너십 해제 - 줄은 남고 등록만으로, 다시 수락하면 같은 줄이 연결됨")
    void remove_thenReaccept_sameRow() {
        // given
        InviteResponse first = partnershipService.invite(a.getId(), new InviteRequest(b.getCompanyCode()));
        partnershipService.acceptById(b.getId(), first.partnershipId());
        flushAndClear();
        Long rowId = counterpartyService.getList(a.getId()).get(0).id();

        // when
        partnershipService.removePartnership(a.getId(), first.partnershipId());
        flushAndClear();

        // then
        List<CounterpartyResponse> afterRemove = counterpartyService.getList(a.getId());
        assertThat(afterRemove).hasSize(1);
        assertThat(afterRemove.get(0).id()).isEqualTo(rowId);
        assertThat(afterRemove.get(0).linked()).isFalse();
        assertThat(afterRemove.get(0).linkedCompanyName()).isNull();

        // when
        InviteResponse second = partnershipService.invite(b.getId(), new InviteRequest(a.getCompanyCode()));
        partnershipService.acceptById(a.getId(), second.partnershipId());
        flushAndClear();

        // then
        List<CounterpartyResponse> afterReaccept = counterpartyService.getList(a.getId());
        assertThat(afterReaccept).hasSize(1);
        assertThat(afterReaccept.get(0).id()).isEqualTo(rowId);
        assertThat(afterReaccept.get(0).linked()).isTrue();
        assertThat(afterReaccept.get(0).partnershipId()).isEqualTo(second.partnershipId());
    }
}
