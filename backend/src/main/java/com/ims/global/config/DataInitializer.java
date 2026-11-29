package com.ims.global.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 기동 시 데모 시드 적재 · 교체
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final DemoSeeder demoSeeder;

    @Override
    public void run(ApplicationArguments args) {
        demoSeeder.seedIfNeeded();
    }
}
