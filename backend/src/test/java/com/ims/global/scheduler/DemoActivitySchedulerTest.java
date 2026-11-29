package com.ims.global.scheduler;

import com.ims.global.demo.DemoActivityGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DemoActivitySchedulerTest {

    @Mock DemoActivityGenerator generator;
    @InjectMocks DemoActivityScheduler scheduler;

    @Test
    @DisplayName("스케줄 실행 - 오늘 데모 거래 생성 호출")
    void run_generatesToday() {
        // when
        scheduler.run();

        // then
        verify(generator).generateToday();
    }

    @Test
    @DisplayName("생성 실패 - 예외를 밖으로 던지지 않음")
    void run_failure_swallowed() {
        // given
        given(generator.generateToday()).willThrow(new IllegalStateException("실패"));

        // when / then
        assertThatCode(() -> scheduler.run()).doesNotThrowAnyException();
        verify(generator).generateToday();
    }
}
