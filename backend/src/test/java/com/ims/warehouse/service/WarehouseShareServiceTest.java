package com.ims.warehouse.service;

import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.support.DomainValidator;
import com.ims.global.support.ShareHistoryWriter;
import com.ims.partnership.service.PartnershipService;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.dto.request.ShareRequest;
import com.ims.warehouse.dto.response.WarehouseShareResponse;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import com.ims.warehouse.repository.WarehouseRepository;
import com.ims.warehouse.dto.response.WarehouseShareHistoryResponse;
import com.ims.warehouse.entity.WarehouseShareHistory;
import com.ims.warehouse.entity.WarehouseShareHistory.ShareAction;
import com.ims.warehouse.repository.WarehouseShareHistoryRepository;
import com.ims.warehouse.repository.WarehouseShareRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

@ExtendWith(MockitoExtension.class)
class WarehouseShareServiceTest {

    @InjectMocks
    private WarehouseShareService warehouseShareService;

    @Mock
    private WarehouseShareRepository warehouseShareRepository;

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private DomainValidator domainValidator;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PartnershipService partnershipService;

    @Mock
    private ShareHistoryWriter shareHistoryWriter;

    @Mock
    private WarehouseShareHistoryRepository warehouseShareHistoryRepository;

    private User owner;
    private User target;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).email("owner@test.com").password("encoded")
                .companyName("A사").companyCode("1000000001").build();

        target = User.builder()
                .id(2L).email("target@test.com").password("encoded")
                .companyName("B사").companyCode("2000000001").build();

        warehouse = Warehouse.builder()
                .id(1L).owner(owner).name("서울 창고").build();
    }

    @Test
    @DisplayName("창고 공유 성공 - 신규 생성")
    void share_success_new() {
        // given
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(true);
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.empty());
        given(warehouseShareRepository.save(any())).willAnswer(i -> i.getArgument(0));

        // when
        ShareRequest request = new ShareRequest("2000000001", SharePermission.VIEW);
        WarehouseShareResponse response = warehouseShareService.share(1L, 1L, request);

        // then
        assertThat(response.permission()).isEqualTo("VIEW");
        then(warehouseShareRepository).should().save(any(WarehouseShare.class));
    }

    @Test
    @DisplayName("창고 공유 성공 - 권한 업데이트")
    void share_success_update() {
        // given
        WarehouseShare existing = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(true);
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(existing));
        given(warehouseShareRepository.save(any())).willReturn(existing);

        // when
        ShareRequest request = new ShareRequest("2000000001", SharePermission.FULL);
        warehouseShareService.share(1L, 1L, request);

        // then
        assertThat(existing.getPermission()).isEqualTo(SharePermission.FULL);
    }

    @Test
    @DisplayName("창고 공유 실패 - 소유자 아님")
    void share_notOwner() {
        // given
        given(domainValidator.getOwnedWarehouse(2L, 1L)).willThrow(new ImsException(ErrorCode.WAREHOUSE_NOT_OWNED));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.share(2L, 1L, new ShareRequest("2000000001", SharePermission.VIEW)))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_NOT_OWNED);
    }

    @Test
    @DisplayName("창고 공유 실패 - Partnership 관계 없음")
    void share_notPartner() {
        // given
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(false);

        // when & then
        assertThatThrownBy(() -> warehouseShareService.share(1L, 1L, new ShareRequest("2000000001", SharePermission.VIEW)))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.NOT_PARTNER);
    }

    @Test
    @DisplayName("공유 회수 성공")
    void revoke_success() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(share));

        // when
        warehouseShareService.revoke(1L, 1L, "2000000001");

        // then
        then(warehouseShareRepository).should().delete(share);
    }

    @Test
    @DisplayName("공유받은 창고 목록 조회 성공")
    void getSharedWarehouses_success() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(warehouseShareRepository.findAllBySharedWithId(2L)).willReturn(List.of(share));

        // when
        List<WarehouseShareResponse> result = warehouseShareService.getSharedWarehouses(2L);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).warehouseName()).isEqualTo("서울 창고");
    }

    @Test
    @DisplayName("공유 회수 실패 - 소유자 아님")
    void revoke_notOwner() {
        // given
        given(domainValidator.getOwnedWarehouse(2L, 1L)).willThrow(new ImsException(ErrorCode.WAREHOUSE_NOT_OWNED));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.revoke(2L, 1L, "2000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_NOT_OWNED);
    }

    @Test
    @DisplayName("공유 회수 실패 - 공유 없음")
    void revoke_shareNotFound() {
        // given
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> warehouseShareService.revoke(1L, 1L, "2000000001"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_SHARE_NOT_FOUND);
    }

    @Test
    @DisplayName("FULL 권한 검증 성공 - 소유자")
    void checkFullAccess_owner() {
        // given
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));

        // when & then
        assertThatNoException().isThrownBy(() -> warehouseShareService.checkFullAccess(1L, 1L));
    }

    @Test
    @DisplayName("FULL 권한 검증 실패 - VIEW 권한만 있음")
    void checkFullAccess_viewOnly() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(share));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.checkFullAccess(2L, 1L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("FULL 권한 검증 실패 - 공유 없음")
    void checkFullAccess_noShare() {
        // given
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> warehouseShareService.checkFullAccess(2L, 1L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("VIEW 권한 검증 성공 - 공유받은 유저")
    void checkViewAccess_shared() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(share));

        // when & then
        assertThatNoException().isThrownBy(() -> warehouseShareService.checkViewAccess(2L, 1L));
    }

    @Test
    @DisplayName("VIEW 권한 검증 실패 - 공유 없음")
    void checkViewAccess_noShare() {
        // given
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> warehouseShareService.checkViewAccess(2L, 1L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("창고 공유 실패 - companyCode에 해당하는 User 없음")
    void share_userNotFound() {
        // given
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("9999999999")).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> warehouseShareService.share(1L, 1L, new ShareRequest("9999999999", SharePermission.VIEW)))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_FOUND);
    }

    @Test
    @DisplayName("VIEW 권한 검증 성공 - FULL 권한 공유자도 조회 통과 (VIEW 이상이면 허용)")
    void checkViewAccess_fullPermissionUser_passes() {
        // given: target은 FULL 권한 — VIEW 이상이면 조회 통과
        WarehouseShare fullShare = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.FULL).build();
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(fullShare));

        // when & then: FULL 권한도 checkViewAccess 통과
        assertThatNoException().isThrownBy(() -> warehouseShareService.checkViewAccess(2L, 1L));
    }

    @Test
    @DisplayName("FULL 권한 검증 성공 - FULL 권한 공유자 통과")
    void checkFullAccess_fullPermissionUser_passes() {
        // given: target은 FULL 권한으로 공유받은 User
        WarehouseShare fullShare = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.FULL).build();
        given(warehouseRepository.findById(1L)).willReturn(Optional.of(warehouse));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(fullShare));

        // when & then: FULL 권한자는 예외 없이 통과
        assertThatNoException().isThrownBy(() -> warehouseShareService.checkFullAccess(2L, 1L));
    }

    // ===================== 비활성 창고 =====================
    // 비활성 창고는 목록과 쓰기에서 빠진다. 다만 과거 이력은 계속 볼 수 있어야 하므로
    // 조회 권한(checkViewAccess)은 통과시킨다.

    @Test
    @DisplayName("쓰기 권한 - 비활성 창고는 소유자도 거부된다")
    void checkFullAccess_inactiveWarehouse_denied() {
        // given
        warehouse.deactivate();
        given(warehouseRepository.findById(warehouse.getId())).willReturn(Optional.of(warehouse));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.checkFullAccess(owner.getId(), warehouse.getId()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_INACTIVE);
    }

    @Test
    @DisplayName("조회 권한 - 비활성 창고도 과거 이력 조회는 가능하다")
    void checkViewAccess_inactiveWarehouse_allowed() {
        // given
        // 닫았다고 지난 데이터가 안 보이면 소프트 삭제의 의미가 없다
        warehouse.deactivate();
        given(warehouseRepository.findById(warehouse.getId())).willReturn(Optional.of(warehouse));

        // when
        Warehouse result = warehouseShareService.checkViewAccess(owner.getId(), warehouse.getId());

        // then
        assertThat(result.isActive()).isFalse();
    }

    @Test
    @DisplayName("접근 가능 창고 ID - 비활성 창고는 제외한다")
    void getAccessibleWarehouseIds_excludesInactive() {
        // given
        given(warehouseRepository.findAllByOwnerIdAndActiveTrue(owner.getId())).willReturn(List.of(warehouse));
        given(warehouseShareRepository.findAllBySharedWithId(owner.getId())).willReturn(List.of());

        // when
        List<Long> result = warehouseShareService.getAccessibleWarehouseIds(owner.getId());

        // then
        assertThat(result).containsExactly(warehouse.getId());
        then(warehouseRepository).should(never()).findAllByOwnerId(any());
    }

    @Test
    @DisplayName("공유받은 창고 목록 - 소유자가 비활성화한 창고는 제외한다")
    void getSharedWarehouses_excludesInactive() {
        // given
        // 남이 비활성화한 창고가 내 공유 목록에 남으면 클릭했을 때 쓰기가 막혀 혼란스럽다
        Warehouse closed = Warehouse.builder()
                .id(99L).owner(owner).name("닫은창고").build();
        closed.deactivate();

        WarehouseShare activeShare = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target)
                .permission(SharePermission.VIEW).build();
        WarehouseShare closedShare = WarehouseShare.builder()
                .id(2L).warehouse(closed).sharedWith(target)
                .permission(SharePermission.VIEW).build();

        given(warehouseShareRepository.findAllBySharedWithId(target.getId()))
                .willReturn(List.of(activeShare, closedShare));

        // when
        List<WarehouseShareResponse> result = warehouseShareService.getSharedWarehouses(target.getId());

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).warehouseId()).isEqualTo(warehouse.getId());
    }

    // ===================== 공유 권한 이력 =====================

    @Test
    @DisplayName("공유 이력 - 새 공유 시 부여 기록")
    void share_new_recordsGrant() {
        // given
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(true);
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.empty());
        given(warehouseShareRepository.save(any())).willAnswer(i -> i.getArgument(0));

        // when
        warehouseShareService.share(1L, 1L, new ShareRequest("2000000001", SharePermission.VIEW));

        // then
        then(shareHistoryWriter).should().record(warehouse, target, ShareAction.GRANT, SharePermission.VIEW, owner);
    }

    @Test
    @DisplayName("공유 이력 - 다른 권한 부여 시 변경 기록")
    void share_otherPermission_recordsChange() {
        // given
        WarehouseShare existing = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(true);
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(existing));
        given(warehouseShareRepository.save(any())).willReturn(existing);

        // when
        warehouseShareService.share(1L, 1L, new ShareRequest("2000000001", SharePermission.FULL));

        // then
        then(shareHistoryWriter).should().record(warehouse, target, ShareAction.CHANGE, SharePermission.FULL, owner);
    }

    @Test
    @DisplayName("공유 이력 - 같은 권한 재부여 시 변경 · 기록 없음")
    void share_samePermission_recordsNothing() {
        // given
        WarehouseShare existing = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.VIEW).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(partnershipService.isPartner(1L, 2L)).willReturn(true);
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(existing));

        // when
        WarehouseShareResponse response =
                warehouseShareService.share(1L, 1L, new ShareRequest("2000000001", SharePermission.VIEW));

        // then
        assertThat(response.permission()).isEqualTo("VIEW");
        then(shareHistoryWriter).shouldHaveNoInteractions();
        then(warehouseShareRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("공유 이력 - 회수 시 잃은 권한과 함께 기록")
    void revoke_recordsRevokeWithLostPermission() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.FULL).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(userRepository.findByCompanyCode("2000000001")).willReturn(Optional.of(target));
        given(warehouseShareRepository.findByWarehouseIdAndSharedWithId(1L, 2L)).willReturn(Optional.of(share));

        // when
        warehouseShareService.revoke(1L, 1L, "2000000001");

        // then
        then(shareHistoryWriter).should().record(warehouse, target, ShareAction.REVOKE, SharePermission.FULL, owner);
    }

    @Test
    @DisplayName("공유 이력 조회 - 소유자에게 최근 이력 반환")
    void getShareHistory_owner() {
        // given
        WarehouseShareHistory history = WarehouseShareHistory.builder()
                .id(7L).warehouse(warehouse).target(target).action(ShareAction.GRANT)
                .permission(SharePermission.VIEW).actor(owner).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(warehouseShareHistoryRepository.findTop50ByWarehouseIdOrderByIdDesc(1L)).willReturn(List.of(history));

        // when
        List<WarehouseShareHistoryResponse> result = warehouseShareService.getShareHistory(1L, 1L);

        // then
        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.targetCompanyName()).isEqualTo("B사");
            assertThat(r.action()).isEqualTo("GRANT");
            assertThat(r.actorCompanyName()).isEqualTo("A사");
        });
    }

    @Test
    @DisplayName("공유 이력 조회 - 소유자가 아니면 403")
    void getShareHistory_notOwner() {
        // given
        given(domainValidator.getOwnedWarehouse(2L, 1L)).willThrow(new ImsException(ErrorCode.WAREHOUSE_NOT_OWNED));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.getShareHistory(2L, 1L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_NOT_OWNED);
        then(warehouseShareHistoryRepository).shouldHaveNoInteractions();
    }

    // ===================== 현재 공유 목록 =====================

    @Test
    @DisplayName("현재 공유 목록 - 소유자에게 회사 코드와 권한 반환")
    void getShares_owner() {
        // given
        WarehouseShare share = WarehouseShare.builder()
                .id(1L).warehouse(warehouse).sharedWith(target).permission(SharePermission.FULL).build();
        given(domainValidator.getOwnedWarehouse(1L, 1L)).willReturn(warehouse);
        given(warehouseShareRepository.findAllByWarehouseId(1L)).willReturn(List.of(share));

        // when
        List<WarehouseShareResponse> result = warehouseShareService.getShares(1L, 1L);

        // then
        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.sharedWithCompanyCode()).isEqualTo("2000000001");
            assertThat(r.permission()).isEqualTo("FULL");
        });
    }

    @Test
    @DisplayName("현재 공유 목록 - 소유자가 아니면 403")
    void getShares_notOwner() {
        // given
        given(domainValidator.getOwnedWarehouse(2L, 1L)).willThrow(new ImsException(ErrorCode.WAREHOUSE_NOT_OWNED));

        // when & then
        assertThatThrownBy(() -> warehouseShareService.getShares(2L, 1L))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_NOT_OWNED);
        then(warehouseShareRepository).should(never()).findAllByWarehouseId(any());
    }
}
