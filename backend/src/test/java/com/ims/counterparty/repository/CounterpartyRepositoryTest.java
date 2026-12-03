package com.ims.counterparty.repository;

import com.ims.counterparty.entity.Counterparty;
import com.ims.global.config.JpaAuditingConfig;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaAuditingConfig.class)
class CounterpartyRepositoryTest {

    @Autowired
    private CounterpartyRepository counterpartyRepository;

    @Autowired
    private UserRepository userRepository;

    private User owner;
    private User other;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.builder()
                .email("owner@test.com").password("pw").companyName("A사").companyCode("1000000001").build());
        other = userRepository.save(User.builder()
                .email("other@test.com").password("pw").companyName("B사").companyCode("2000000002").build());
    }

    private Counterparty row(User rowOwner, String name, User linked) {
        return Counterparty.builder().owner(rowOwner).name(name).linkedUser(linked).build();
    }

    @Test
    @DisplayName("같은 주인의 같은 이름 - 저장 거부")
    void save_duplicateName_rejected() {
        // given
        counterpartyRepository.saveAndFlush(row(owner, "소매 채널", null));

        // when & then
        assertThatThrownBy(() -> counterpartyRepository.saveAndFlush(row(owner, "소매 채널", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("주인이 다르면 같은 이름 허용")
    void save_sameNameDifferentOwner_allowed() {
        // given
        counterpartyRepository.saveAndFlush(row(owner, "소매 채널", null));

        // when
        Counterparty saved = counterpartyRepository.saveAndFlush(row(other, "소매 채널", null));

        // then
        assertThat(saved.getId()).isNotNull();
    }

    @Test
    @DisplayName("연결 회사가 없는 줄은 여러 개 허용")
    void save_multipleUnlinked_allowed() {
        // when
        counterpartyRepository.saveAndFlush(row(owner, "소매 채널", null));
        counterpartyRepository.saveAndFlush(row(owner, "온라인몰", null));

        // then
        assertThat(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(owner.getId())).hasSize(2);
    }

    @Test
    @DisplayName("같은 회사에 연결된 줄 둘 - 저장 거부")
    void save_duplicateLinkedUser_rejected() {
        // given
        counterpartyRepository.saveAndFlush(row(owner, "B사", other));

        // when & then
        assertThatThrownBy(() -> counterpartyRepository.saveAndFlush(row(owner, "비전전자", other)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("목록 조회 - 내 줄만 이름순")
    void findAllByOwner_sortedByName() {
        // given
        counterpartyRepository.save(row(owner, "소매 채널", null));
        counterpartyRepository.save(row(owner, "B사", other));
        counterpartyRepository.save(row(other, "A사", owner));

        // when
        List<Counterparty> result = counterpartyRepository.findAllByOwnerIdOrderByNameAsc(owner.getId());

        // then
        assertThat(result).extracting(Counterparty::getName).containsExactly("B사", "소매 채널");
    }

    @Test
    @DisplayName("남의 줄 ID로 조회 - 빈 결과")
    void findByIdAndOwnerId_otherOwner_empty() {
        // given
        Counterparty saved = counterpartyRepository.save(row(other, "소매 채널", null));

        // when & then
        assertThat(counterpartyRepository.findByIdAndOwnerId(saved.getId(), owner.getId())).isEmpty();
        assertThat(counterpartyRepository.findByIdAndOwnerId(saved.getId(), other.getId())).isPresent();
    }
}
