package com.ims.counterparty.service;

import com.ims.counterparty.dto.response.CounterpartyOptionResponse;
import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.partnership.dto.request.InviteRequest;
import com.ims.partnership.dto.response.InviteResponse;
import com.ims.partnership.entity.Partnership;
import com.ims.partnership.entity.Partnership.PartnershipStatus;
import com.ims.partnership.repository.PartnershipRepository;
import com.ims.partnership.service.PartnershipService;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.service.WarehouseShareService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class CounterpartyServiceTest {

    @InjectMocks
    private CounterpartyService counterpartyService;

    @Mock
    private CounterpartyRepository counterpartyRepository;

    @Mock
    private PartnershipRepository partnershipRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PartnershipService partnershipService;

    @Mock
    private InventoryHistoryRepository inventoryHistoryRepository;

    @Mock
    private WarehouseShareService warehouseShareService;

    private User owner;
    private User partner;
    private User exPartner;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(1L).email("a@test.com").password("pw")
                .companyName("A사").companyCode("1000000001").build();
        partner = User.builder().id(2L).email("b@test.com").password("pw")
                .companyName("B사").companyCode("2000000001").build();
        exPartner = User.builder().id(3L).email("c@test.com").password("pw")
                .companyName("C사").companyCode("3000000001").build();
    }

    private Counterparty row(Long id, String name, User linked) {
        return Counterparty.builder().id(id).owner(owner).name(name).linkedUser(linked).build();
    }

    private Partnership accepted(Long id, User main, User sub) {
        return Partnership.builder().id(id).main(main).sub(sub).status(PartnershipStatus.ACCEPTED).build();
    }

    private void givenAcceptedPartnerships(List<Partnership> asMain, List<Partnership> asSub) {
        given(partnershipRepository.findAllByMainIdAndStatus(1L, PartnershipStatus.ACCEPTED)).willReturn(asMain);
        given(partnershipRepository.findAllBySubIdAndStatus(1L, PartnershipStatus.ACCEPTED)).willReturn(asSub);
    }

    @Test
    @DisplayName("목록 - 수락된 파트너십이 있는 줄만 연결됨, 회사명 · 코드 · 파트너십 ID 포함")
    void getList_linkedOnlyWithAcceptedPartnership() {
        // given
        given(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(1L)).willReturn(List.of(
                row(10L, "비전전자", partner), row(11L, "소매 채널", null), row(12L, "옛 거래처", exPartner)));
        givenAcceptedPartnerships(List.of(accepted(100L, owner, partner)), List.of());

        // when
        List<CounterpartyResponse> result = counterpartyService.getList(1L);

        // then
        assertThat(result).containsExactly(
                new CounterpartyResponse(10L, "비전전자", true, "B사", "2000000001", 100L),
                new CounterpartyResponse(11L, "소매 채널", false, null, null, null),
                new CounterpartyResponse(12L, "옛 거래처", false, null, null, null));
    }

    @Test
    @DisplayName("목록 - 나를 초대한 파트너도 연결됨")
    void getList_linkedWhenInvitedByPartner() {
        // given
        given(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(1L)).willReturn(List.of(row(10L, "B사", partner)));
        givenAcceptedPartnerships(List.of(), List.of(accepted(200L, partner, owner)));

        // when
        List<CounterpartyResponse> result = counterpartyService.getList(1L);

        // then
        assertThat(result).containsExactly(new CounterpartyResponse(10L, "B사", true, "B사", "2000000001", 200L));
    }

    @Test
    @DisplayName("등록 - 앞뒤 공백을 뺀 이름으로 저장")
    void create_trimsName() {
        // given
        given(counterpartyRepository.existsByOwnerIdAndName(1L, "소매 채널")).willReturn(false);
        given(userRepository.getReferenceById(1L)).willReturn(owner);
        given(counterpartyRepository.save(any())).willAnswer(i -> i.getArgument(0));

        // when
        CounterpartyResponse response = counterpartyService.create(1L, "  소매 채널 ");

        // then
        assertThat(response.name()).isEqualTo("소매 채널");
        assertThat(response.linked()).isFalse();
    }

    @Test
    @DisplayName("등록 실패 - 같은 이름이 이미 있음")
    void create_duplicateName() {
        // given
        given(counterpartyRepository.existsByOwnerIdAndName(1L, "소매 채널")).willReturn(true);

        // when & then
        assertThatThrownBy(() -> counterpartyService.create(1L, "소매 채널"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DUPLICATE_COUNTERPARTY_NAME);
        then(counterpartyRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("이름 수정 - 연결 상태 유지")
    void rename_keepsLink() {
        // given
        Counterparty counterparty = row(10L, "B사", partner);
        given(counterpartyRepository.findByIdAndOwnerId(10L, 1L)).willReturn(Optional.of(counterparty));
        given(counterpartyRepository.existsByOwnerIdAndName(1L, "비전전자")).willReturn(false);
        givenAcceptedPartnerships(List.of(accepted(100L, owner, partner)), List.of());

        // when
        CounterpartyResponse response = counterpartyService.rename(1L, 10L, "비전전자");

        // then
        assertThat(response).isEqualTo(new CounterpartyResponse(10L, "비전전자", true, "B사", "2000000001", 100L));
    }

    @Test
    @DisplayName("이름 수정 - 같은 이름으로 다시 저장하면 중복 검사 없이 통과")
    void rename_sameName_passes() {
        // given
        Counterparty counterparty = row(11L, "소매 채널", null);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        givenAcceptedPartnerships(List.of(), List.of());

        // when
        CounterpartyResponse response = counterpartyService.rename(1L, 11L, "소매 채널 ");

        // then
        assertThat(response.name()).isEqualTo("소매 채널");
        then(counterpartyRepository).should(never()).existsByOwnerIdAndName(any(), any());
    }

    @Test
    @DisplayName("이름 수정 실패 - 다른 줄이 쓰는 이름")
    void rename_duplicateName() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(row(11L, "소매 채널", null)));
        given(counterpartyRepository.existsByOwnerIdAndName(1L, "온라인몰")).willReturn(true);

        // when & then
        assertThatThrownBy(() -> counterpartyService.rename(1L, 11L, "온라인몰"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DUPLICATE_COUNTERPARTY_NAME);
    }

    @Test
    @DisplayName("이름 수정 실패 - 남의 줄은 없는 줄과 같은 응답")
    void rename_notOwned() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(99L, 1L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> counterpartyService.rename(1L, 99L, "이름"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_NOT_FOUND);
    }

    @Test
    @DisplayName("삭제 - 등록만 상태")
    void delete_registered() {
        // given
        Counterparty counterparty = row(11L, "소매 채널", null);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        givenAcceptedPartnerships(List.of(), List.of());

        // when
        counterpartyService.delete(1L, 11L);

        // then
        then(counterpartyRepository).should().delete(counterparty);
    }

    @Test
    @DisplayName("삭제 - 파트너십이 해제된 줄은 연결 회사가 남아 있어도 삭제")
    void delete_exPartner() {
        // given
        Counterparty counterparty = row(12L, "옛 거래처", exPartner);
        given(counterpartyRepository.findByIdAndOwnerId(12L, 1L)).willReturn(Optional.of(counterparty));
        givenAcceptedPartnerships(List.of(accepted(100L, owner, partner)), List.of());

        // when
        counterpartyService.delete(1L, 12L);

        // then
        then(counterpartyRepository).should().delete(counterparty);
    }

    @Test
    @DisplayName("삭제 실패 - 연결됨 상태")
    void delete_linked() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(10L, 1L)).willReturn(Optional.of(row(10L, "B사", partner)));
        givenAcceptedPartnerships(List.of(accepted(100L, owner, partner)), List.of());

        // when & then
        assertThatThrownBy(() -> counterpartyService.delete(1L, 10L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_LINKED);
        then(counterpartyRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("연결 초대 - 줄에 대상 회사를 적고 초대 발송")
    void inviteLink_setsTargetThenInvites() {
        // given
        Counterparty counterparty = row(11L, "비전전자", null);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(partner));
        givenAcceptedPartnerships(List.of(), List.of());
        given(counterpartyRepository.findByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(Optional.empty());
        given(partnershipService.invite(1L, new InviteRequest("2000000001")))
                .willReturn(new InviteResponse(100L, "token"));

        // when
        InviteResponse response = counterpartyService.inviteLink(1L, 11L, "2000000001");

        // then
        assertThat(response.partnershipId()).isEqualTo(100L);
        assertThat(counterparty.getLinkedUser()).isEqualTo(partner);
    }

    @Test
    @DisplayName("연결 초대 - 같은 회사로 다시 초대")
    void inviteLink_sameTargetAgain_invites() {
        // given
        Counterparty counterparty = row(11L, "비전전자", partner);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(partner));
        givenAcceptedPartnerships(List.of(), List.of());
        given(counterpartyRepository.findByOwnerIdAndLinkedUserId(1L, 2L)).willReturn(Optional.of(counterparty));
        given(partnershipService.invite(1L, new InviteRequest("2000000001")))
                .willReturn(new InviteResponse(101L, "token"));

        // when
        InviteResponse response = counterpartyService.inviteLink(1L, 11L, "2000000001");

        // then
        assertThat(response.partnershipId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("연결 초대 실패 - 없는 회사 코드")
    void inviteLink_unknownCompany() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(row(11L, "비전전자", null)));
        given(userRepository.findByCompanyCode("9999999999")).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> counterpartyService.inviteLink(1L, 11L, "9999999999"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_FOUND);
        then(partnershipService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("연결 초대 실패 - 자기 회사 코드")
    void inviteLink_self() {
        // given
        Counterparty counterparty = row(11L, "비전전자", null);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        given(userRepository.findByCompanyCode("1000000001")).willReturn(Optional.of(owner));

        // when & then
        assertThatThrownBy(() -> counterpartyService.inviteLink(1L, 11L, "1000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.SELF_INVITE);
        assertThat(counterparty.getLinkedUser()).isNull();
    }

    @Test
    @DisplayName("연결 초대 실패 - 이미 연결됨 상태인 줄")
    void inviteLink_alreadyLinked() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(10L, 1L)).willReturn(Optional.of(row(10L, "B사", partner)));
        given(userRepository.findByCompanyCode("3000000001")).willReturn(Optional.of(exPartner));
        givenAcceptedPartnerships(List.of(accepted(100L, owner, partner)), List.of());

        // when & then
        assertThatThrownBy(() -> counterpartyService.inviteLink(1L, 10L, "3000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_ALREADY_LINKED);
        then(partnershipService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("연결 초대 실패 - 대상 회사가 이미 다른 줄에 적혀 있음")
    void inviteLink_companyTakenByAnotherRow() {
        // given
        Counterparty counterparty = row(11L, "비전전자", null);
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(counterparty));
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(partner));
        givenAcceptedPartnerships(List.of(), List.of());
        given(counterpartyRepository.findByOwnerIdAndLinkedUserId(1L, 2L))
                .willReturn(Optional.of(row(10L, "B사", partner)));

        // when & then
        assertThatThrownBy(() -> counterpartyService.inviteLink(1L, 11L, "2000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_COMPANY_TAKEN);
        assertThat(counterparty.getLinkedUser()).isNull();
        then(partnershipService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("연결 초대 실패 - 남의 줄은 없는 줄과 같은 응답")
    void inviteLink_notOwned() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(99L, 1L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> counterpartyService.inviteLink(1L, 99L, "2000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_NOT_FOUND);
    }

    @Test
    @DisplayName("삭제 실패 - 입출고 이력이 참조하는 줄")
    void delete_inUse() {
        // given
        given(counterpartyRepository.findByIdAndOwnerId(11L, 1L)).willReturn(Optional.of(row(11L, "소매 채널", null)));
        givenAcceptedPartnerships(List.of(), List.of());
        given(inventoryHistoryRepository.existsByCounterpartyId(11L)).willReturn(true);

        // when & then
        assertThatThrownBy(() -> counterpartyService.delete(1L, 11L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_IN_USE);
        then(counterpartyRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("선택지 - 쓰기 권한이 있는 창고의 소유자 목록을 ID와 이름으로")
    void getOptions_ownersList() {
        // given
        Warehouse warehouse = Warehouse.builder().id(5L).owner(owner).name("서울창고").build();
        given(warehouseShareService.checkFullAccess(2L, 5L)).willReturn(warehouse);
        given(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(1L))
                .willReturn(List.of(row(10L, "비전전자", partner), row(11L, "소매 채널", null)));

        // when
        List<CounterpartyOptionResponse> options = counterpartyService.getOptions(2L, 5L);

        // then
        assertThat(options).containsExactly(
                new CounterpartyOptionResponse(10L, "비전전자"), new CounterpartyOptionResponse(11L, "소매 채널"));
    }

    @Test
    @DisplayName("선택지 실패 - 쓰기 권한이 없으면 목록을 읽지 않음")
    void getOptions_noFullAccess() {
        // given
        given(warehouseShareService.checkFullAccess(3L, 5L))
                .willThrow(new ImsException(ErrorCode.WAREHOUSE_ACCESS_DENIED));

        // when & then
        assertThatThrownBy(() -> counterpartyService.getOptions(3L, 5L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_ACCESS_DENIED);
        then(counterpartyRepository).shouldHaveNoInteractions();
    }
}
