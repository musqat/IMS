package com.ims.global.demo;

import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.config.DemoSeeder;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.inventory.repository.InventoryRepository;
import com.ims.item.entity.Bom;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.BomRepository;
import com.ims.item.repository.ItemRepository;
import com.ims.production.repository.ProductionRepository;
import com.ims.production.repository.SettlementRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 데모 하루치 거래 — 실제 서비스 경로로 입고 · 출고 · 생산 등록
 * 확인 방법 : 하루 한 번 검사나 안전재고 보충을 빼면 실패
 */
@SpringBootTest
@ActiveProfiles("test")
class DemoActivityGeneratorTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired DemoActivityGenerator generator;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired ItemRepository itemRepository;
    @Autowired BomRepository bomRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryHistoryRepository inventoryHistoryRepository;
    @Autowired ProductionRepository productionRepository;
    @Autowired SettlementRepository settlementRepository;
    @Autowired CounterpartyRepository counterpartyRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    private static final LocalDate DAY = LocalDate.of(2026, 11, 30);

    private Long shortPartInventoryId;
    private Long emptyProductInventoryId;

    @BeforeEach
    void setUp() {
        settlementRepository.deleteAll();
        productionRepository.deleteAll();
        inventoryHistoryRepository.deleteAll();
        counterpartyRepository.deleteAll();
        inventoryRepository.deleteAll();
        bomRepository.deleteAll();
        itemRepository.deleteAll();
        warehouseRepository.deleteAll();
        userRepository.deleteAll();
    }

    /** 파트너 줄이 남으면 다른 테스트의 사용자 삭제가 막힘 */
    @AfterEach
    void tearDown() {
        inventoryHistoryRepository.deleteAll();
        counterpartyRepository.deleteAll();
    }

    /** 완성품 둘(하나는 재고 0), 안전재고 미만 부품 하나, 넉넉한 부품 하나 */
    private void createDemo() {
        User main = userRepository.save(User.builder().email(DemoSeeder.MAIN_EMAIL).password("pw")
                .companyName("아이테크조립(주)").companyCode("DEMO01").build());
        Warehouse warehouse = warehouseRepository.save(Warehouse.builder()
                .owner(main).name(DemoActivityGenerator.WAREHOUSE_NAME).build());
        Item speaker = item(main, "F001", ItemType.PRODUCT);
        Item hub = item(main, "F002", ItemType.PRODUCT);
        Item pcb = item(main, "P001", ItemType.PART);
        Item ic = item(main, "P005", ItemType.PART);
        bomRepository.save(Bom.builder().parent(speaker).child(pcb).quantity(1).build());
        bomRepository.save(Bom.builder().parent(speaker).child(ic).quantity(2).build());
        bomRepository.save(Bom.builder().parent(hub).child(pcb).quantity(1).build());
        inventory(warehouse, speaker, 50, 10);
        emptyProductInventoryId = inventory(warehouse, hub, 0, 5).getId();
        shortPartInventoryId = inventory(warehouse, pcb, 5, 20).getId();
        inventory(warehouse, ic, 300, 20);
    }

    private Item item(User owner, String code, ItemType type) {
        return itemRepository.save(Item.builder().owner(owner).itemCode(code).name(code).type(type).build());
    }

    private Inventory inventory(Warehouse warehouse, Item item, int quantity, int safetyStock) {
        return inventoryRepository.save(Inventory.builder()
                .warehouse(warehouse).item(item).quantity(quantity).safetyStock(safetyStock).build());
    }

    private long demoHistoryCount() {
        return inventoryHistoryRepository.findAll().stream()
                .map(InventoryHistory::getMemo)
                .filter(DemoActivityGenerator.MEMO::equals)
                .count();
    }

    @Test
    @DisplayName("오늘 거래 없음 - 데모 메모로 입출고 이력과 생산 기록 생성, 재고는 0 이상")
    void generate_firstTime_createsActivity() {
        // given
        createDemo();

        // when
        boolean generated = generator.generate(DAY);

        // then
        assertThat(generated).isTrue();
        assertThat(demoHistoryCount()).isPositive();
        assertThat(productionRepository.count()).isPositive();
        List<Inventory> inventories = inventoryRepository.findAll();
        assertThat(inventories).allSatisfy(inv -> assertThat(inv.getQuantity()).isNotNegative());
        assertThat(inventoryRepository.findById(emptyProductInventoryId).orElseThrow().getQuantity()).isZero();
    }

    @Test
    @DisplayName("안전재고 미만 부품 - 안전재고 이상으로 보충")
    void generate_partBelowSafety_restocks() {
        // given
        createDemo();

        // when
        generator.generate(DAY);

        // then
        Inventory part = inventoryRepository.findById(shortPartInventoryId).orElseThrow();
        assertThat(part.getQuantity()).isGreaterThanOrEqualTo(part.getSafetyStock());
    }

    @Test
    @DisplayName("같은 날 두 번 - 두 번째는 건너뜀")
    void generate_twiceSameDay_skipsSecond() {
        // given
        createDemo();
        generator.generate(DAY);
        long histories = inventoryHistoryRepository.count();
        long records = productionRepository.count();

        // when
        boolean generated = generator.generate(DAY);

        // then
        assertThat(generated).isFalse();
        assertThat(inventoryHistoryRepository.count()).isEqualTo(histories);
        assertThat(productionRepository.count()).isEqualTo(records);
    }

    @Test
    @DisplayName("한 달치 날짜 - 날마다 거래 생성, 재고는 늘 0 이상")
    void generate_manyDays_keepsStockNonNegative() {
        // given
        createDemo();

        for (int i = 0; i < 30; i++) {
            // when — 하루 한 번 검사를 넘기려고 그날 이력을 비움
            inventoryHistoryRepository.deleteAll();
            boolean generated = generator.generate(DAY.plusDays(i));

            // then
            assertThat(generated).isTrue();
            assertThat(inventoryRepository.findAll()).allSatisfy(inv -> assertThat(inv.getQuantity()).isNotNegative());
        }
        assertThat(productionRepository.count()).isGreaterThanOrEqualTo(30);
    }

    @Test
    @DisplayName("데모 계정 없음 - 아무것도 하지 않음")
    void generate_noDemo_skips() {
        // when
        boolean generated = generator.generate(DAY);

        // then
        assertThat(generated).isFalse();
        assertThat(inventoryHistoryRepository.count()).isZero();
    }

    @Test
    @DisplayName("입고는 부품을 대는 파트너, 출고는 완성품을 받는 파트너를 상대로 기록")
    void generate_recordsCounterparties() {
        // given
        createDemo();

        // when
        generator.generate(DAY);

        // then
        List<String> suppliers = counterpartyNames("IN");
        List<String> customers = counterpartyNames("OUT");
        assertThat(suppliers).isNotEmpty().allMatch(DemoActivityGenerator.SUPPLIERS::contains);
        assertThat(customers).isNotEmpty().allMatch(DemoActivityGenerator.CUSTOMERS::contains);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inventory_histories WHERE type IN ('IN', 'OUT') AND counterparty_id IS NULL",
                Long.class)).isZero();
    }

    private List<String> counterpartyNames(String type) {
        return jdbcTemplate.queryForList(
                "SELECT c.name FROM inventory_histories h JOIN counterparties c ON c.id = h.counterparty_id WHERE h.type = ?",
                String.class, type);
    }
}
