package com.ims.global.config;

import com.ims.global.scheduler.DemoActivityScheduler;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 기동 시 데모 시드 적재 · 교체, 오늘 데모 거래가 없으면 생성
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final DemoSeeder demoSeeder;
    private final DemoActivityScheduler demoActivityScheduler;

    @Override
    public void run(ApplicationArguments args) {
        demoSeeder.seedIfNeeded();
        demoActivityScheduler.run();
    }
}
