package com.ims.inventory.service;

import com.ims.counterparty.dto.response.CounterpartyOptionResponse;
import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.counterparty.service.CounterpartyService;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.inventory.dto.request.AdjustRequest;
import com.ims.inventory.dto.request.InboundRequest;
import com.ims.inventory.dto.request.OutboundRequest;
import com.ims.inventory.dto.response.InventoryExportRow;
import com.ims.inventory.dto.response.InventoryHistoryResponse;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.inventory.repository.InventoryRepository;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.ItemRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import com.ims.warehouse.repository.WarehouseRepository;
import com.ims.warehouse.repository.WarehouseShareRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 입출고의 입고처 · 출고처가 창고 소유자의 파트너 목록을 따르는지 서비스와 DB를 함께 확인
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InventoryCounterpartyIntegrationTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired InventoryService inventoryService;
    @Autowired CounterpartyService counterpartyService;
    @Autowired CounterpartyRepository counterpartyRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryHistoryRepository inventoryHistoryRepository;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired WarehouseShareRepository warehouseShareRepository;
    @Autowired ItemRepository itemRepository;

    private User owner;
    private User fullPartner;
    private User stranger;
    private Warehouse warehouse;
    private Item item;
    private Inventory inventory;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.builder()
                .email("cp-owner@test.com").password("pw").companyName("조립사").companyCode("CPT0000001").build());
        fullPartner = userRepository.save(User.builder()
                .email("cp-full@test.com").password("pw").companyName("물류사").companyCode("CPT0000002").build());
        stranger = userRepository.save(User.builder()
                .email("cp-other@test.com").password("pw").companyName("다른 회사").companyCode("CPT0000003").build());
        warehouse = warehouseRepository.save(Warehouse.builder().owner(owner).name("조립창고").build());
        warehouseShareRepository.save(WarehouseShare.builder()
                .warehouse(warehouse).sharedWith(fullPartner).permission(SharePermission.FULL).build());
        item = itemRepository.save(Item.builder()
                .owner(owner).itemCode("CP-ITEM-1").name("완성품").type(ItemType.PRODUCT).build());
        inventory = inventoryRepository.save(Inventory.builder()
                .warehouse(warehouse).item(item).quantity(100).safetyStock(10).build());
    }

    private List<InventoryHistory> histories() {
        return inventoryHistoryRepository.findAllByInventoryId(inventory.getId(), PageRequest.of(0, 20)).getContent();
    }

    @Test
    @DisplayName("전체 권한 파트너가 새 이름으로 출고 - 창고 소유자 목록에 등록되고 이력이 그 줄을 가리킴")
    void adjustOut_byFullPartner_createsInOwnersList() {
        // when
        inventoryService.adjustOut(fullPartner.getId(), warehouse.getId(), item.getId(),
                new OutboundRequest(10, "납품", null, "소매 채널"));

        // then
        List<Counterparty> ownersList = counterpartyRepository.findAllByOwnerIdOrderByNameAsc(owner.getId());
        assertThat(ownersList).extracting(Counterparty::getName).containsExactly("소매 채널");
        assertThat(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(fullPartner.getId())).isEmpty();
        assertThat(histories()).singleElement().satisfies(history -> {
            assertThat(history.getType()).isEqualTo(InventoryHistoryType.OUT);
            assertThat(history.getCounterparty().getId()).isEqualTo(ownersList.get(0).getId());
        });
    }

    @Test
    @DisplayName("같은 이름으로 다시 입출고 - 줄은 하나")
    void sameNameTwice_singleRow() {
        // when
        inventoryService.adjustOut(owner.getId(), warehouse.getId(), item.getId(),
                new OutboundRequest(10, null, null, "소매 채널"));
        inventoryService.adjustIn(owner.getId(), warehouse.getId(), item.getId(),
                new InboundRequest(5, "반품", null, " 소매 채널 "));

        // then
        assertThat(counterpartyRepository.findAllByOwnerIdOrderByNameAsc(owner.getId())).hasSize(1);
        assertThat(histories()).hasSize(2)
                .allSatisfy(history -> assertThat(history.getCounterparty().getName()).isEqualTo("소매 채널"));
    }

    @Test
    @DisplayName("다른 회사 목록의 줄 ID로 출고 - 404, 재고 그대로")
    void adjustOut_otherOwnersCounterpartyId_notFound() {
        // given
        Long strangersRowId = counterpartyService.create(stranger.getId(), "남의 거래처").id();

        // when & then
        assertThatThrownBy(() -> inventoryService.adjustOut(owner.getId(), warehouse.getId(), item.getId(),
                new OutboundRequest(10, null, strangersRowId, null)))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_NOT_FOUND);
        assertThat(inventoryRepository.findById(inventory.getId()).orElseThrow().getQuantity()).isEqualTo(100);
        assertThat(histories()).isEmpty();
    }

    @Test
    @DisplayName("입출고에 쓴 줄 삭제 - 409")
    void delete_usedCounterparty_rejected() {
        // given
        Long rowId = counterpartyService.create(owner.getId(), "소매 채널").id();
        inventoryService.adjustOut(owner.getId(), warehouse.getId(), item.getId(),
                new OutboundRequest(10, null, rowId, null));

        // when & then
        assertThatThrownBy(() -> counterpartyService.delete(owner.getId(), rowId))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COUNTERPARTY_IN_USE);
    }

    @Test
    @DisplayName("상대 없는 출고와 실사 보정 - 이력의 상대는 빈 값")
    void withoutCounterparty_historyHasNone() {
        // when
        inventoryService.adjustOut(owner.getId(), warehouse.getId(), item.getId(), new OutboundRequest(10, null));
        inventoryService.adjust(owner.getId(), warehouse.getId(), item.getId(), new AdjustRequest(80, "실사"));

        // then
        assertThat(histories()).hasSize(2)
                .allSatisfy(history -> assertThat(history.getCounterparty()).isNull());
    }

    @Test
    @DisplayName("선택지 - 전체 권한 파트너는 창고 소유자의 목록, 조회 권한 파트너는 403")
    void getOptions_byPermission() {
        // given
        counterpartyService.create(owner.getId(), "소매 채널");
        counterpartyService.create(fullPartner.getId(), "물류사의 거래처");
        warehouseShareRepository.save(WarehouseShare.builder()
                .warehouse(warehouse).sharedWith(stranger).permission(SharePermission.VIEW).build());

        // when & then
        assertThat(counterpartyService.getOptions(fullPartner.getId(), warehouse.getId()))
                .extracting(CounterpartyOptionResponse::name).containsExactly("소매 채널");
        assertThatThrownBy(() -> counterpartyService.getOptions(stranger.getId(), warehouse.getId()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WAREHOUSE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("이력 · 엑셀 조회 - 조회 권한 파트너에게도 상대 이름 포함")
    void history_includesCounterpartyName() {
        // given
        warehouseShareRepository.save(WarehouseShare.builder()
                .warehouse(warehouse).sharedWith(stranger).permission(SharePermission.VIEW).build());
        inventoryService.adjustOut(owner.getId(), warehouse.getId(), item.getId(),
                new OutboundRequest(10, "납품", null, "소매 채널"));
        inventoryService.adjust(owner.getId(), warehouse.getId(), item.getId(), new AdjustRequest(80, "실사"));

        // when
        List<InventoryHistoryResponse> history = inventoryService
                .getHistory(stranger.getId(), warehouse.getId(), item.getId(), PageRequest.of(0, 20)).getContent();
        List<InventoryExportRow> export = inventoryService.getWarehouseHistory(
                stranger.getId(), warehouse.getId(), null, LocalDate.now().minusDays(1), LocalDate.now());

        // then
        assertThat(history).extracting(InventoryHistoryResponse::type, InventoryHistoryResponse::counterpartyName)
                .containsExactly(tuple(InventoryHistoryType.ADJUSTMENT, null), tuple(InventoryHistoryType.OUT, "소매 채널"));
        assertThat(export).extracting(InventoryExportRow::type, InventoryExportRow::counterpartyName)
                .containsExactlyInAnyOrder(tuple(InventoryHistoryType.ADJUSTMENT, null), tuple(InventoryHistoryType.OUT, "소매 채널"));
    }
}
