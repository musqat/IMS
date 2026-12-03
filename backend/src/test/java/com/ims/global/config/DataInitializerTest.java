package com.ims.global.config;

import com.ims.counterparty.service.CounterpartyBackfill;
import com.ims.global.common.DependencyHealthService;
import com.ims.global.scheduler.DemoActivityScheduler;
import com.ims.global.scheduler.SettlementJobScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock DependencyHealthService dependencyHealthService;
    @Mock DemoSeeder demoSeeder;
    @Mock CounterpartyBackfill counterpartyBackfill;
    @Mock SettlementJobScheduler settlementJobScheduler;
    @Mock DemoActivityScheduler demoActivityScheduler;
    @InjectMocks DataInitializer dataInitializer;

    @Test
    @DisplayName("기동 순서 - 의존성 연결 → 데모 시드 → 파트너 목록 채우기 → 결산 따라잡기 → 오늘 데모 거래")
    void run_order() {
        // when
        dataInitializer.run(null);

        // then
        InOrder order = inOrder(dependencyHealthService, demoSeeder, counterpartyBackfill, settlementJobScheduler, demoActivityScheduler);
        order.verify(dependencyHealthService).check();
        order.verify(demoSeeder).seedIfNeeded();
        order.verify(counterpartyBackfill).run();
        order.verify(settlementJobScheduler).catchUp();
        order.verify(demoActivityScheduler).run();
    }

    @Test
    @DisplayName("데모 시드 실패 - 기동은 계속, 뒤 단계도 실행")
    void run_seedFails_continues() {
        // given
        willThrow(new IllegalStateException("시드 실패")).given(demoSeeder).seedIfNeeded();

        // when / then
        assertThatCode(() -> dataInitializer.run(null)).doesNotThrowAnyException();
        verify(counterpartyBackfill).run();
        verify(settlementJobScheduler).catchUp();
        verify(demoActivityScheduler).run();
    }
}
