package com.ims.global.scheduler;

import com.ims.production.entity.ProductionStatus;
import com.ims.production.repository.ProductionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementJobScheduler {

    /** 실행일 기준 시간대. JVM 기본 시간대와 무관하게 서울 */
    static final ZoneId KST = ZoneId.of("Asia/Seoul");

    static final String PARAM_RUN_DATE = "runDate";

    private final JobLauncher jobLauncher;
    private final Job settlementJob;
    private final ProductionRepository productionRepository;

    /**
     * 놓친 자정 결산 따라잡기 — 기동 때 호출
     * - 서버가 00:05에 잠들어 있으면 그날 결산이 통째로 빠짐
     * - 오늘 0시 이전 PENDING이 남아 있으면 오늘 실행일로 결산. 이미 끝난 실행일은 Spring Batch가 막음
     */
    public void catchUp() {
        LocalDate today = LocalDate.now(KST);
        if (productionRepository.existsByStatusAndCreatedAtBefore(ProductionStatus.PENDING, today.atStartOfDay())) {
            log.info("결산 따라잡기 - 오늘 0시 이전 PENDING 있음, runDate={}", today);
            runFor(today);
        }
    }

    /**
     * 매일 00:05(KST) 결산 배치 실행
     */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Seoul")
    public void runSettlementJob() {
        runFor(LocalDate.now(KST));
    }

    /**
     * 지정한 실행일로 결산 Job을 기동한다.
     * - JobParameter를 실행일로 고정해 Spring Batch의 JobInstance 유일성을 중복 실행 방지에 쓴다
     */
    void runFor(LocalDate runDate) {
        try {
            JobParameters params = new JobParametersBuilder()
                    .addString(PARAM_RUN_DATE, runDate.toString())
                    .toJobParameters();
            jobLauncher.run(settlementJob, params);
            log.info("결산 배치 실행 완료 - runDate={}", runDate);
        } catch (JobInstanceAlreadyCompleteException e) {
            // 오류가 아니라 정상적인 중복 방지 동작이다.
            log.info("결산 배치 이미 완료됨 - runDate={}", runDate);
        } catch (Exception e) {
            log.error("결산 배치 실행 실패 - runDate={}", runDate, e);
        }
    }
}
