package com.ims.counterparty.service;

import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class CounterpartyLinkerTest {

    @InjectMocks
    private CounterpartyLinker counterpartyLinker;

    @Mock
    private CounterpartyRepository counterpartyRepository;

    private User owner;
    private User company;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(1L).email("a@test.com").password("pw")
                .companyName("A사").companyCode("1000000001").build();
        company = User.builder().id(2L).email("b@test.com").password("pw")
                .companyName("B사").companyCode("2000000001").build();
    }

    @Test
    @DisplayName("이미 그 회사에 연결된 줄이 있으면 그대로")
    void ensureLinked_alreadyLinked_noChange() {
        // given
        given(counterpartyRepository.existsByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(true);

        // when
        counterpartyLinker.ensureLinked(owner, company);

        // then
        then(counterpartyRepository).should(never()).save(any());
        then(counterpartyRepository).should(never()).findByOwnerIdAndName(any(), any());
    }

    @Test
    @DisplayName("회사명과 같은 이름의 연결 없는 줄이 있으면 그 줄에 연결")
    void ensureLinked_sameNameUnlinked_linksExistingRow() {
        // given
        Counterparty registered = Counterparty.builder().id(10L).owner(owner).name("B사").build();
        given(counterpartyRepository.existsByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(false);
        given(counterpartyRepository.findByOwnerIdAndName(1L, "B사")).willReturn(Optional.of(registered));

        // when
        counterpartyLinker.ensureLinked(owner, company);

        // then
        assertThat(registered.getLinkedUser()).isEqualTo(company);
        then(counterpartyRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("맞는 줄이 없으면 회사명으로 새 줄")
    void ensureLinked_noRow_createsWithCompanyName() {
        // given
        given(counterpartyRepository.existsByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(false);
        given(counterpartyRepository.findByOwnerIdAndName(1L, "B사")).willReturn(Optional.empty());

        // when
        counterpartyLinker.ensureLinked(owner, company);

        // then
        ArgumentCaptor<Counterparty> saved = ArgumentCaptor.forClass(Counterparty.class);
        then(counterpartyRepository).should().save(saved.capture());
        assertThat(saved.getValue().getOwner()).isEqualTo(owner);
        assertThat(saved.getValue().getName()).isEqualTo("B사");
        assertThat(saved.getValue().getLinkedUser()).isEqualTo(company);
    }

    @Test
    @DisplayName("같은 회사명의 다른 회사가 그 이름을 쓰고 있으면 회사 코드를 더한 이름으로 새 줄")
    void ensureLinked_sameNameLinkedToAnother_createsWithCode() {
        // given
        User sameNameCompany = User.builder().id(3L).email("b2@test.com").password("pw")
                .companyName("B사").companyCode("3000000001").build();
        Counterparty taken = Counterparty.builder().id(10L).owner(owner).name("B사").linkedUser(sameNameCompany).build();
        given(counterpartyRepository.existsByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(false);
        given(counterpartyRepository.findByOwnerIdAndName(1L, "B사")).willReturn(Optional.of(taken));

        // when
        counterpartyLinker.ensureLinked(owner, company);

        // then
        ArgumentCaptor<Counterparty> saved = ArgumentCaptor.forClass(Counterparty.class);
        then(counterpartyRepository).should().save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("B사 (2000000001)");
        assertThat(saved.getValue().getLinkedUser()).isEqualTo(company);
        assertThat(taken.getLinkedUser()).isEqualTo(sameNameCompany);
    }
}
