package com.ims.inventory.repository;

import com.ims.counterparty.entity.Counterparty;
import com.ims.counterparty.repository.CounterpartyRepository;
import com.ims.global.config.JpaAuditingConfig;
import com.ims.inventory.dto.response.CounterpartySummaryRow;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.ItemRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaAuditingConfig.class)
class CounterpartySummaryQueryTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2026, 11, 1, 0, 0);
    private static final LocalDateTime TO = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Autowired InventoryHistoryRepository inventoryHistoryRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired CounterpartyRepository counterpartyRepository;
    @Autowired ItemRepository itemRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired UserRepository userRepository;
    @Autowired TestEntityManager em;
    @Autowired JdbcTemplate jdbcTemplate;

    private User owner;
    private Warehouse warehouse;
    private Inventory product;
    private Inventory part;
    private Counterparty retail;
    private Counterparty supplier;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.builder()
                .email("owner@test.com").password("pw").companyName("조립사").companyCode("1000000001").build());
        warehouse = warehouseRepository.save(Warehouse.builder().owner(owner).name("조립창고").build());
        product = inventory(warehouse, "F001", ItemType.PRODUCT);
        part = inventory(warehouse, "P001", ItemType.PART);
        retail = counterpartyRepository.save(Counterparty.builder().owner(owner).name("소매 채널").build());
        supplier = counterpartyRepository.save(Counterparty.builder().owner(owner).name("비전전자").build());
    }

    private Inventory inventory(Warehouse target, String code, ItemType type) {
        Item item = itemRepository.save(Item.builder().owner(owner).itemCode(code).name(code).type(type).build());
        return inventoryRepository.save(Inventory.builder().warehouse(target).item(item).quantity(1000).safetyStock(0).build());
    }

    /** 생성 시각은 감사 기능이 넣으므로 저장 뒤 SQL로 덮어씀 */
    private void history(Inventory inventory, InventoryHistoryType type, int delta, Counterparty counterparty, LocalDateTime at) {
        InventoryHistory saved = inventoryHistoryRepository.saveAndFlush(InventoryHistory.builder()
                .inventory(inventory).type(type).delta(delta).counterparty(counterparty).build());
        jdbcTemplate.update("UPDATE inventory_histories SET created_at = ? WHERE id = ?", at, saved.getId());
    }

    private List<CounterpartySummaryRow> summarize() {
        em.clear();
        return inventoryHistoryRepository.summarizeByCounterparty(warehouse.getId(), FROM, TO);
    }

    @Test
    @DisplayName("파트너별 합산 - 품목이 달라도 같은 상대로 묶고 출고는 양수")
    void summarize_groupsByCounterparty() {
        // given
        LocalDateTime inRange = FROM.plusDays(3);
        history(product, InventoryHistoryType.OUT, -10, retail, inRange);
        history(part, InventoryHistoryType.OUT, -4, retail, inRange);
        history(part, InventoryHistoryType.IN, 50, supplier, inRange);
        history(product, InventoryHistoryType.IN, 2, retail, inRange);

        // when
        List<CounterpartySummaryRow> rows = summarize();

        // then
        assertThat(rows).containsExactlyInAnyOrder(
                new CounterpartySummaryRow(retail.getId(), "소매 채널", 2, 14, 3),
                new CounterpartySummaryRow(supplier.getId(), "비전전자", 50, 0, 1));
    }

    @Test
    @DisplayName("상대 없이 기록한 입출고 - ID가 null인 한 줄로 합산")
    void summarize_withoutCounterparty_singleRow() {
        // given
        LocalDateTime inRange = FROM.plusDays(3);
        history(product, InventoryHistoryType.OUT, -5, null, inRange);
        history(part, InventoryHistoryType.IN, 7, null, inRange);

        // when
        List<CounterpartySummaryRow> rows = summarize();

        // then
        assertThat(rows).containsExactly(new CounterpartySummaryRow(null, null, 7, 5, 2));
    }

    @Test
    @DisplayName("실사 보정 · 결산 차감 제외")
    void summarize_excludesOtherTypes() {
        // given
        LocalDateTime inRange = FROM.plusDays(3);
        history(product, InventoryHistoryType.OUT, -10, retail, inRange);
        history(product, InventoryHistoryType.ADJUSTMENT, -3, null, inRange);
        history(part, InventoryHistoryType.PRODUCTION_DEDUCTION, -20, null, inRange);

        // when
        List<CounterpartySummaryRow> rows = summarize();

        // then
        assertThat(rows).containsExactly(new CounterpartySummaryRow(retail.getId(), "소매 채널", 0, 10, 1));
    }

    @Test
    @DisplayName("기간 경계 - 시작 시각 포함, 끝 시각 제외")
    void summarize_periodBoundaries() {
        // given
        history(product, InventoryHistoryType.OUT, -1, retail, FROM.minusSeconds(1));
        history(product, InventoryHistoryType.OUT, -2, retail, FROM);
        history(product, InventoryHistoryType.OUT, -4, retail, TO.minusSeconds(1));
        history(product, InventoryHistoryType.OUT, -8, retail, TO);

        // when
        List<CounterpartySummaryRow> rows = summarize();

        // then
        assertThat(rows).containsExactly(new CounterpartySummaryRow(retail.getId(), "소매 채널", 0, 6, 2));
    }

    @Test
    @DisplayName("다른 창고의 이력 제외")
    void summarize_otherWarehouseExcluded() {
        // given
        Warehouse other = warehouseRepository.save(Warehouse.builder().owner(owner).name("부품창고").build());
        Inventory otherInventory = inventory(other, "F002", ItemType.PRODUCT);
        history(otherInventory, InventoryHistoryType.OUT, -99, retail, FROM.plusDays(3));

        // when & then
        assertThat(summarize()).isEmpty();
    }
}
