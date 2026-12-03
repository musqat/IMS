package com.ims.counterparty.service;

import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.user.entity.User;
import com.ims.warehouse.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class CounterpartyResolverTest {

    @InjectMocks
    private CounterpartyResolver counterpartyResolver;

    @Mock
    private CounterpartyRepository counterpartyRepository;

    private User owner;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(1L).email("a@test.com").password("pw")
                .companyName("A사").companyCode("1000000001").build();
        warehouse = Warehouse.builder().id(5L).owner(owner).name("서울창고").build();
    }

    @Test
    @DisplayName("ID · 이름 둘 다 없음 - 상대 없는 입출고")
    void resolve_none_returnsNull() {
        // when & then
        assertThat(counterpartyResolver.resolve(warehouse, null, null)).isNull();
        assertThat(counterpartyResolver.resolve(warehouse, null, "   ")).isNull();
        then(counterpartyRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("ID · 이름을 함께 보냄 - 400")
    void resolve_both_rejected() {
        // when & then
        assertThatThrownBy(() -> counterpartyResolver.resolve(warehouse, 10L, "소매 채널"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_COUNTERPARTY_CHOICE);
        then(counterpartyRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("ID - 창고 소유자의 줄 반환")
    void resolve_byId_ownersRow() {
        // given
        Counterparty row = Counterparty.builder().id(10L).owner(owner).name("소매 채널").build();
        given(counterpartyRepository.findByIdAndOwnerId(10L, 1L)).willReturn(Optional.of(row));

        // when & then
        assertThat(counterpartyResolver.resolve(warehouse, 10L, null)).isSameAs(row);
    }

    @Test
    @DisplayName("ID - 창고 소유자의 줄이 아니면 없는 줄과 같은 응답")
    void resolve_byId_notOwnersRow() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(99L, 1L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> counterpartyResolver.resolve(warehouse, 99L, null))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_NOT_FOUND);
    }

    @Test
    @DisplayName("이름 - 같은 이름의 줄이 있으면 그 줄, 새로 만들지 않음")
    void resolve_byName_existing() {
        // given
        Counterparty row = Counterparty.builder().id(10L).owner(owner).name("소매 채널").build();
        given(counterpartyRepository.findByOwnerIdAndName(1L, "소매 채널")).willReturn(Optional.of(row));

        // when & then
        assertThat(counterpartyResolver.resolve(warehouse, null, " 소매 채널 ")).isSameAs(row);
        then(counterpartyRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("이름 - 없는 이름은 창고 소유자 목록에 등록")
    void resolve_byName_createsInOwnersList() {
        // given
        given(counterpartyRepository.findByOwnerIdAndName(1L, "온라인몰")).willReturn(Optional.empty());
        given(counterpartyRepository.save(any())).willAnswer(i -> i.getArgument(0));

        // when
        Counterparty created = counterpartyResolver.resolve(warehouse, null, " 온라인몰");

        // then
        assertThat(created.getOwner()).isEqualTo(owner);
        assertThat(created.getName()).isEqualTo("온라인몰");
        assertThat(created.getLinkedUser()).isNull();
    }
}
