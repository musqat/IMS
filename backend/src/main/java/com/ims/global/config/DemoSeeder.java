package com.ims.global.config;

import com.ims.user.dto.request.RegisterRequest;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;

/**
 * 데모 계정과 시드 데이터 적재 · 날짜가 밀렸거나 이력에 상대 파트너가 없는 옛 시드 교체
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoSeeder {

    public static final String MAIN_EMAIL = "a@ims.dev";
    static final String PASSWORD = "Test1234!";

    /** 데모 창고 이력이 이 기간 동안 없으면 교체. 매일 거래 생성이 멈춘 경우 */
    static final int STALE_AFTER_DAYS = 7;

    /** A: 메인 데모 계정(조립사), B · C: A가 초대한 파트너, D: 물류(초대 대기), E: A를 초대한 파트너 */
    private static final List<RegisterRequest> ACCOUNTS = List.of(
            new RegisterRequest(MAIN_EMAIL, PASSWORD, "아이테크조립(주)"),
            new RegisterRequest("b@ims.dev", PASSWORD, "비전전자(주)"),
            new RegisterRequest("c@ims.dev", PASSWORD, "씨메카닉스(주)"),
            new RegisterRequest("d@ims.dev", PASSWORD, "디로지스(주)"),
            new RegisterRequest("e@ims.dev", PASSWORD, "이스마트코리아(주)"));

    private final UserRepository userRepository;
    private final UserService userService;
    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    /**
     * 데모 계정이 없으면 적재, 시드가 밀렸거나 옛 형태면 데모 데이터를 지우고 다시 적재. 계정 행은 남겨 ID · 세션 유지
     * 데이터가 새것이어도 방문자가 바꾼 비밀번호 · 회사명은 원복
     */
    @Transactional
    public void seedIfNeeded() {
        if (userRepository.existsByEmail(MAIN_EMAIL)) {
            if (!isStale() && hasCounterparties()) {
                ACCOUNTS.forEach(this::restoreOrRegister);
                log.info("[DemoSeeder] Seed data is fresh. Accounts restored.");
                return;
            }
            log.info("[DemoSeeder] Seed data is stale. Replacing demo data...");
            runScript("demo-reset.sql");
        }
        ACCOUNTS.forEach(this::restoreOrRegister);
        runScript("seed.sql");
        log.info("[DemoSeeder] Seed data applied.");
    }

    /** 있는 계정은 비밀번호 · 회사명 원복, 없는 계정은 생성 */
    private void restoreOrRegister(RegisterRequest account) {
        userRepository.findByEmail(account.email()).ifPresentOrElse(
                user -> restore(user, account),
                () -> userService.register(account));
    }

    private void restore(User user, RegisterRequest account) {
        user.updatePassword(passwordEncoder.encode(account.password()));
        user.updateCompanyName(account.companyName());
    }

    /** 메인 데모 계정 창고의 가장 최근 입출고 이력 기준. 이력이 없으면 교체 */
    private boolean isStale() {
        Boolean stale = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(h.created_at) < NOW() - make_interval(days => ?), TRUE) "
                        + "FROM inventory_histories h JOIN inventories i ON i.id = h.inventory_id "
                        + "JOIN warehouses w ON w.id = i.warehouse_id JOIN users u ON u.id = w.owner_id "
                        + "WHERE u.email = ?",
                Boolean.class, STALE_AFTER_DAYS, MAIN_EMAIL);
        return Boolean.TRUE.equals(stale);
    }

    /** 메인 데모 계정 창고의 입고 · 출고 이력에 상대 파트너가 하나라도 있는지 */
    private boolean hasCounterparties() {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM inventory_histories h JOIN inventories i ON i.id = h.inventory_id "
                        + "JOIN warehouses w ON w.id = i.warehouse_id JOIN users u ON u.id = w.owner_id "
                        + "WHERE u.email = ? AND h.counterparty_id IS NOT NULL)",
                Boolean.class, MAIN_EMAIL);
        return Boolean.TRUE.equals(exists);
    }

    /** 현재 트랜잭션의 커넥션으로 스크립트 실행 */
    private void runScript(String path) {
        Connection conn = DataSourceUtils.getConnection(dataSource);
        try {
            ScriptUtils.executeSqlScript(conn,
                    new EncodedResource(new ClassPathResource(path), StandardCharsets.UTF_8));
        } finally {
            DataSourceUtils.releaseConnection(conn, dataSource);
        }
    }
}
