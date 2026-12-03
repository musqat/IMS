package com.ims.global.config;

import com.ims.counterparty.service.CounterpartyBackfill;
import com.ims.global.common.DependencyHealthService;
import com.ims.global.scheduler.DemoActivityScheduler;
import com.ims.global.scheduler.SettlementJobScheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 기동 작업 — 의존성 연결 → 데모 시드 → 파트너 목록 채우기 → 결산 따라잡기 → 오늘 데모 거래
 */
@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final DependencyHealthService dependencyHealthService;
    private final DemoSeeder demoSeeder;
    private final CounterpartyBackfill counterpartyBackfill;
    private final SettlementJobScheduler settlementJobScheduler;
    private final DemoActivityScheduler demoActivityScheduler;

    /** 단계별 실패는 기록만. 한 단계 실패가 서버 기동과 다음 단계를 막지 않음 */
    @Override
    public void run(ApplicationArguments args) {
        step("의존성 연결", this::warmUp);
        step("데모 시드", demoSeeder::seedIfNeeded);
        step("파트너 목록 채우기", counterpartyBackfill::run);
        step("결산 따라잡기", settlementJobScheduler::catchUp);
        step("데모 거래", demoActivityScheduler::run);
    }

    /** DB · Redis 첫 연결을 기동 때 맺어 첫 사용자 요청이 연결 비용을 내지 않게 */
    private void warmUp() {
        long start = System.currentTimeMillis();
        var status = dependencyHealthService.check();
        log.info("[Startup] 의존성 연결 {}ms {}", System.currentTimeMillis() - start, status);
    }

    private void step(String name, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("[Startup] {} 실패", name, e);
        }
    }
}
