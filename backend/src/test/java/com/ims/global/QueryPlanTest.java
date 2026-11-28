package com.ims.global;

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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 조회 패턴 인덱스의 실행 계획 확인 — 운영 규모 데이터에서 Seq Scan 회피 여부
 * 확인 방법 : 엔티티의 인덱스 선언 제거 시 실패
 * Postgres 전용, H2에서는 건너뜀. 실행은 ./gradlew concurrencyTestPg
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_DRIVER", matches = "org.postgresql.Driver")
class QueryPlanTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired ItemRepository itemRepository;

    private Long warehouseId;

    /** 창고 20개 × 품목 50개 재고, 재고마다 이력 200건(1년치), 생산 기록 10만 건 중 PENDING 50건 */
    @BeforeEach
    void setUp() {
        truncate();
        User owner = userRepository.save(User.builder()
                .email("plan@test.com").password("pw").companyName("계획").companyCode("PLAN01").build());
        for (int w = 0; w < 20; w++) {
            Warehouse warehouse = warehouseRepository.save(
                    Warehouse.builder().owner(owner).name("창고" + w).build());
            if (w == 0) warehouseId = warehouse.getId();
        }
        for (int i = 0; i < 50; i++) {
            itemRepository.save(Item.builder()
                    .owner(owner).itemCode("ITEM-" + i).name("품목" + i).type(ItemType.PART).build());
        }

        jdbcTemplate.execute("""
                INSERT INTO inventories (warehouse_id, item_id, quantity, safety_stock, created_at, updated_at)
                SELECT w.id, i.id, 100, 0, now(), now() FROM warehouses w CROSS JOIN items i
                """);
        jdbcTemplate.execute("""
                INSERT INTO inventory_histories (inventory_id, type, delta, created_at)
                SELECT inv.id,
                       (ARRAY['IN','OUT','ADJUSTMENT','PRODUCTION_DEDUCTION'])[1 + g % 4],
                       1,
                       timestamp '2026-01-01' + ((g * 37 + inv.id) % 8760) * interval '1 hour'
                FROM inventories inv CROSS JOIN generate_series(1, 200) g
                """);
        jdbcTemplate.execute("""
                INSERT INTO production_records (warehouse_id, item_id, quantity, status, created_at, updated_at)
                SELECT (SELECT min(id) FROM warehouses), (SELECT min(id) FROM items), 1,
                       CASE WHEN g <= 50 THEN 'PENDING' ELSE 'SETTLED' END, now(), now()
                FROM generate_series(1, 100000) g
                """);
        jdbcTemplate.execute("ANALYZE");
    }

    /** 끝난 뒤 대량 데이터 비우기 */
    @AfterEach
    void truncate() {
        jdbcTemplate.execute("TRUNCATE users RESTART IDENTITY CASCADE");
    }

    private String explain(String sql, Object... args) {
        List<String> lines = jdbcTemplate.queryForList("EXPLAIN ANALYZE " + sql, String.class, args);
        String plan = String.join("\n", lines);
        System.out.println("[실행 계획]\n" + plan);
        return plan;
    }

    @Test
    @DisplayName("자정 배치 대상 조회 - 생산 기록 10만 건 중 PENDING의 인덱스 조회")
    void pendingRecords_useStatusIndex() {
        // when
        String plan = explain("""
                SELECT p.* FROM production_records p
                JOIN warehouses w ON w.id = p.warehouse_id
                JOIN items i ON i.id = p.item_id
                JOIN users u ON u.id = i.owner_id
                WHERE p.status = 'PENDING'
                """);

        // then
        assertThat(plan).contains("idx_production_records_status");
        assertThat(plan).doesNotContain("Seq Scan on production_records");
    }

    @Test
    @DisplayName("창고 기간 이력 조회 - 이력 20만 건에서 재고별 기간의 인덱스 조회")
    void warehouseHistories_useInventoryCreatedAtIndex() {
        // when
        String plan = explain("""
                SELECT h.*, inv.*, i.* FROM inventory_histories h
                JOIN inventories inv ON inv.id = h.inventory_id
                JOIN items i ON i.id = inv.item_id
                WHERE inv.warehouse_id = ?
                  AND h.type IN ('OUT', 'PRODUCTION_DEDUCTION')
                  AND h.created_at BETWEEN timestamp '2026-03-01' AND timestamp '2026-03-31'
                """, warehouseId);

        // then
        assertThat(plan).contains("idx_inventory_histories_inventory_created");
        assertThat(plan).doesNotContain("Seq Scan on inventory_histories");
    }
}
