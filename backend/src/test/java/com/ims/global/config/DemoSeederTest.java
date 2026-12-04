package com.ims.global.config;

import com.ims.global.demo.DemoActivityGenerator;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 데모 시드 적재 · 오래된 시드 교체 · 실제 시드 위 하루치 거래
 * 확인 방법 : 교체 조건이나 삭제 범위를 바꾸면 실패
 * Postgres 전용(시드 SQL이 Postgres 문법), H2에서는 건너뜀. 실행은 ./gradlew concurrencyTestPg
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_DRIVER", matches = "org.postgresql.Driver")
class DemoSeederTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired DemoSeeder demoSeeder;
    @Autowired DemoActivityGenerator demoActivityGenerator;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE users RESTART IDENTITY CASCADE");
        jdbcTemplate.execute("DELETE FROM idempotency_records");
    }

    @Test
    @DisplayName("데모 계정 없음 - 계정 다섯과 시드 적재, 메인 계정의 파트너 셋은 연결된 줄이고 입출고 이력에 상대가 있음")
    void seedIfNeeded_empty_appliesSeed() {
        // when
        demoSeeder.seedIfNeeded();

        // then
        assertThat(countDemoUsers()).isEqualTo(5);
        assertThat(countDemoWarehouses()).isEqualTo(5);
        assertThat(count("production_records")).isPositive();
        assertThat(jdbcTemplate.queryForList(
                "SELECT c.name FROM counterparties c JOIN users u ON u.id = c.owner_id "
                        + "WHERE u.email = 'a@ims.dev' AND c.linked_user_id IS NOT NULL ORDER BY c.name", String.class))
                .containsExactly("비전전자", "씨메카닉스", "이스마트코리아(주)");
        assertThat(countMainHistories("h.counterparty_id IS NOT NULL")).isPositive();
        assertThat(countMainHistories("h.type IN ('IN', 'OUT') AND h.counterparty_id IS NULL")).isPositive();
        assertThat(countMainHistories("h.type NOT IN ('IN', 'OUT') AND h.counterparty_id IS NOT NULL")).isZero();
    }

    @Test
    @DisplayName("시드가 새것 - 데이터는 그대로, 방문자가 바꾼 비밀번호 · 회사명만 원복")
    void seedIfNeeded_fresh_keepsDataRestoresAccounts() {
        // given
        demoSeeder.seedIfNeeded();
        Long warehouseId = mainWarehouseId();
        jdbcTemplate.update("UPDATE users SET password = 'changed', company_name = '바뀐 이름' WHERE email = 'a@ims.dev'");

        // when
        demoSeeder.seedIfNeeded();

        // then
        assertThat(mainWarehouseId()).isEqualTo(warehouseId);
        User main = userRepository.findByEmail("a@ims.dev").orElseThrow();
        assertThat(main.getCompanyName()).isEqualTo("아이테크조립(주)");
        assertThat(passwordEncoder.matches(DemoSeeder.PASSWORD, main.getPassword())).isTrue();
    }

    @Test
    @DisplayName("시드가 오래됨 - 데모 데이터만 다시 적재, 데모 계정 ID · 방문자 계정과 그 창고는 유지")
    void seedIfNeeded_stale_replacesDemoDataOnly() {
        // given
        demoSeeder.seedIfNeeded();
        Long oldWarehouseId = mainWarehouseId();
        User visitor = userRepository.save(User.builder()
                .email("visitor@test.com").password("pw").companyName("방문자").companyCode("VISIT1").build());
        Warehouse visitorWarehouse = warehouseRepository.save(Warehouse.builder().owner(visitor).name("방문자창고").build());
        Long mainId = userRepository.findByEmail("a@ims.dev").orElseThrow().getId();
        jdbcTemplate.update("INSERT INTO partnerships (main_id, sub_id, status, invite_token, created_at) "
                + "VALUES (?, ?, 'ACCEPTED', 'visitor-token', NOW())", mainId, visitor.getId());
        jdbcTemplate.update("INSERT INTO warehouse_shares (warehouse_id, shared_with_id, permission, created_at) "
                + "VALUES (?, ?, 'VIEW', NOW())", visitorWarehouse.getId(), mainId);
        jdbcTemplate.update("INSERT INTO counterparties (owner_id, name, linked_user_id, created_at) VALUES (?, '방문자', ?, NOW())",
                mainId, visitor.getId());
        jdbcTemplate.update("INSERT INTO counterparties (owner_id, name, linked_user_id, created_at) VALUES (?, '데모 조립사', ?, NOW())",
                visitor.getId(), mainId);
        jdbcTemplate.update("UPDATE users SET password = 'changed', company_name = '바뀐 이름' WHERE id = ?", mainId);
        jdbcTemplate.update("UPDATE inventory_histories SET created_at = created_at - INTERVAL '30 day'");

        // when
        demoSeeder.seedIfNeeded();

        // then
        assertThat(mainWarehouseId()).isNotEqualTo(oldWarehouseId);
        assertThat(countDemoUsers()).isEqualTo(5);
        assertThat(countDemoWarehouses()).isEqualTo(5);
        User main = userRepository.findByEmail("a@ims.dev").orElseThrow();
        assertThat(main.getId()).isEqualTo(mainId);
        assertThat(main.getCompanyName()).isEqualTo("아이테크조립(주)");
        assertThat(passwordEncoder.matches(DemoSeeder.PASSWORD, main.getPassword())).isTrue();
        assertThat(userRepository.findById(visitor.getId())).isPresent();
        assertThat(warehouseRepository.findById(visitorWarehouse.getId())).isPresent();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM partnerships WHERE sub_id = ?", Long.class, visitor.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM warehouse_shares WHERE warehouse_id = ?", Long.class, visitorWarehouse.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM counterparties c JOIN users u ON u.id = c.owner_id WHERE u.email LIKE '%@ims.dev'",
                Long.class)).isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM counterparties WHERE owner_id = ?", Long.class, visitor.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("이력에 상대 파트너가 없는 옛 시드 - 날짜가 새것이어도 다시 적재")
    void seedIfNeeded_noCounterparties_replaces() {
        // given
        demoSeeder.seedIfNeeded();
        Long oldWarehouseId = mainWarehouseId();
        jdbcTemplate.update("UPDATE inventory_histories SET counterparty_id = NULL");

        // when
        demoSeeder.seedIfNeeded();

        // then
        assertThat(mainWarehouseId()).isNotEqualTo(oldWarehouseId);
        assertThat(countMainHistories("h.counterparty_id IS NOT NULL")).isPositive();
    }

    @Test
    @DisplayName("시드 적재 뒤 데모 거래 - 실제 시드의 자재 명세로 하루치 생성, 재고는 0 이상")
    void generateToday_afterSeed_createsActivity() {
        // given
        demoSeeder.seedIfNeeded();
        long records = count("production_records");

        // when
        boolean generated = demoActivityGenerator.generateToday();

        // then
        assertThat(generated).isTrue();
        assertThat(count("production_records")).isGreaterThan(records);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inventories WHERE quantity < 0", Long.class)).isZero();
    }

    /** 메인 데모 계정 창고의 이력 가운데 조건에 맞는 행 수 */
    private Long countMainHistories(String condition) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM inventory_histories h "
                + "JOIN inventories i ON i.id = h.inventory_id JOIN warehouses w ON w.id = i.warehouse_id "
                + "JOIN users u ON u.id = w.owner_id WHERE u.email = 'a@ims.dev' AND " + condition, Long.class);
    }

    private Long mainWarehouseId() {
        return jdbcTemplate.queryForObject("SELECT MIN(w.id) FROM warehouses w JOIN users u ON u.id = w.owner_id "
                + "WHERE u.email = 'a@ims.dev'", Long.class);
    }

    private long countDemoUsers() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE email LIKE '%@ims.dev'", Long.class);
    }

    private long countDemoWarehouses() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM warehouses w JOIN users u ON u.id = w.owner_id "
                + "WHERE u.email LIKE '%@ims.dev'", Long.class);
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }
}
