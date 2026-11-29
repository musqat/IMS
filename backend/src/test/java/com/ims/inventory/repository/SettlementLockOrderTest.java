package com.ims.inventory.repository;

import com.ims.inventory.entity.Inventory;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.ItemRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 결산의 부품 재고 일괄 락 순서 — 겹치는 부품을 잠그는 두 결산의 교착 방지
 * 확인 방법 : 일괄 락 조회의 정렬 제거 시 실패
 * Postgres 전용, H2에서는 건너뜀. 실행은 ./gradlew concurrencyTestPg
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_DRIVER", matches = "org.postgresql.Driver")
class SettlementLockOrderTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired InventoryRepository inventoryRepository;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired ItemRepository itemRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired TransactionTemplate transactionTemplate;

    private Long warehouseId;
    private final List<Long> itemIds = new ArrayList<>();
    private final List<Long> inventoryIds = new ArrayList<>();

    /** 품목 ID 역순으로 재고를 만들고 첫 재고를 갱신해 저장 위치를 맨 뒤로 */
    @BeforeEach
    void setUp() {
        truncate();
        User owner = userRepository.save(User.builder()
                .email("lock@test.com").password("pw").companyName("락").companyCode("LOCK01").build());
        Warehouse warehouse = warehouseRepository.save(Warehouse.builder().owner(owner).name("락창고").build());
        warehouseId = warehouse.getId();

        List<Item> items = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            items.add(itemRepository.save(Item.builder()
                    .owner(owner).itemCode("LOCK-" + i).name("부품" + i).type(ItemType.PART).build()));
        }
        for (int i = items.size() - 1; i >= 0; i--) {
            Inventory inventory = inventoryRepository.save(Inventory.builder()
                    .warehouse(warehouse).item(items.get(i)).quantity(10).safetyStock(0).build());
            itemIds.add(items.get(i).getId());
            inventoryIds.add(inventory.getId());
        }
        jdbcTemplate.update("UPDATE inventories SET quantity = quantity + 1 WHERE id = ?", inventoryIds.get(0));
    }

    @AfterEach
    void truncate() {
        jdbcTemplate.execute("TRUNCATE users RESTART IDENTITY CASCADE");
        itemIds.clear();
        inventoryIds.clear();
    }

    @Test
    @DisplayName("부품 재고 일괄 락 - 저장 위치나 품목 순서와 무관하게 재고 ID 순")
    void lockAll_ordersByInventoryId() {
        // when
        List<Long> locked = transactionTemplate.execute(status ->
                inventoryRepository.findAllByWarehouseIdAndItemIdInForUpdate(warehouseId, itemIds).stream()
                        .map(Inventory::getId)
                        .toList());

        // then
        assertThat(locked).containsExactlyElementsOf(inventoryIds);
    }
}
