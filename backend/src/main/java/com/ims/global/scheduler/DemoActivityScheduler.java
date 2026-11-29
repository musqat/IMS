package com.ims.global.scheduler;

import com.ims.global.demo.DemoActivityGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 데모 하루치 거래 스케줄 — 매일 00:10(서울), 자정 결산 뒤
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoActivityScheduler {

    private final DemoActivityGenerator generator;

    /** 생성 실패는 기록만. 데모 거래가 서버 기동 · 결산을 막지 않음 */
    @Scheduled(cron = "0 10 0 * * *", zone = "Asia/Seoul")
    public void run() {
        try {
            generator.generateToday();
        } catch (RuntimeException e) {
            log.warn("[DemoActivity] 데모 거래 생성 실패", e);
        }
    }
}
