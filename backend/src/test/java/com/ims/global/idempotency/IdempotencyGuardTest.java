package com.ims.global.idempotency;

import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 멱등 키 통합 테스트 — 실제 트랜잭션 안의 키 저장 · 처리 동반 여부
 * 확인 방법 : 키 저장을 처리 트랜잭션 밖으로 옮기면 롤백 테스트 실패
 */
@SpringBootTest
@ActiveProfiles("test")
class IdempotencyGuardTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired IdempotencyGuard guard;
    @Autowired IdempotencyRecordRepository repository;
    @Autowired JdbcTemplate jdbcTemplate;

    private static final Long USER = 1L;
    private static final String ENDPOINT = "/api/v1/warehouses/1/inventories/1/out";

    /** 요청 본문 자리 */
    record Body(int quantity) {}

    private static final Body REQUEST = new Body(3);

    /** 응답 자리 */
    record Result(String label, int count) {}

    private final AtomicInteger calls = new AtomicInteger();

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        calls.set(0);
    }

    private Result process() {
        int n = calls.incrementAndGet();
        return new Result("처리", n);
    }

    @Test
    @DisplayName("같은 키 두 번 - 한 번만 처리, 처음 응답 반환")
    void sameKey_processesOnce() {
        // when
        Result first = guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);
        Result second = guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);

        // then
        assertThat(calls.get()).isEqualTo(1);
        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("다른 키 - 각각 처리")
    void differentKeys_processEach() {
        // when
        guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);
        guard.run(USER, "key-2", ENDPOINT, REQUEST, Result.class, this::process);

        // then
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("키 없음 - 저장 없이 매번 처리")
    void noKey_processesEveryTime() {
        // when
        guard.run(USER, null, ENDPOINT, REQUEST, Result.class, this::process);
        guard.run(USER, " ", ENDPOINT, REQUEST, Result.class, this::process);

        // then
        assertThat(calls.get()).isEqualTo(2);
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("처리 롤백 - 키도 롤백, 같은 키 재시도 처리")
    void rollback_releasesKey() {
        // given
        assertThatThrownBy(() -> guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, () -> {
            calls.incrementAndGet();
            throw new ImsException(ErrorCode.INSUFFICIENT_STOCK);
        })).isInstanceOf(ImsException.class);

        // when
        Result retried = guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);

        // then
        assertThat(retried.count()).isEqualTo(2);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키 다른 경로 - 409")
    void sameKey_otherEndpoint_conflict() {
        // given
        guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);

        // when · then
        assertThatThrownBy(() -> guard.run(USER, "key-1", "/api/v1/warehouses/1/inventories/1/in",
                REQUEST, Result.class, this::process))
                .isInstanceOf(ImsException.class)
                .extracting(e -> ((ImsException) e).getErrorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키 다른 본문 - 409, 처리 없음")
    void sameKey_otherBody_conflict() {
        // given
        guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);

        // when · then
        assertThatThrownBy(() -> guard.run(USER, "key-1", ENDPOINT, new Body(30), Result.class, this::process))
                .isInstanceOf(ImsException.class)
                .extracting(e -> ((ImsException) e).getErrorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 사용자 같은 키 - 각자 처리")
    void sameKey_otherUser_processesEach() {
        // when
        guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process);
        guard.run(2L, "key-1", ENDPOINT, REQUEST, Result.class, this::process);

        // then
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("길이 한도 초과 키 - 400")
    void tooLongKey_badRequest() {
        // given
        String longKey = "k".repeat(IdempotencyGuard.MAX_KEY_LENGTH + 1);

        // when · then
        assertThatThrownBy(() -> guard.run(USER, longKey, ENDPOINT, REQUEST, Result.class, this::process))
                .isInstanceOf(ImsException.class)
                .extracting(e -> ((ImsException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_IDEMPOTENCY_KEY);
        assertThat(calls.get()).isZero();
    }

    @Test
    @DisplayName("같은 키 동시 도착 - 한 번만 처리, 늦은 쪽은 처음 응답")
    void sameKey_concurrent_processesOnce() throws Exception {
        // given - 먼저 들어간 요청의 처리 중 같은 키 추가 도착
        CountDownLatch firstInside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Result>> futures = new ArrayList<>();

        // when
        futures.add(pool.submit(() -> guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, () -> {
            firstInside.countDown();
            await(release);
            return process();
        })));
        firstInside.await(5, TimeUnit.SECONDS);
        futures.add(pool.submit(() -> guard.run(USER, "key-1", ENDPOINT, REQUEST, Result.class, this::process)));
        Thread.sleep(300);
        release.countDown();

        Result first = futures.get(0).get(10, TimeUnit.SECONDS);
        Result second = futures.get(1).get(10, TimeUnit.SECONDS);
        pool.shutdown();

        // then
        assertThat(calls.get()).isEqualTo(1);
        assertThat(second).isEqualTo(first);
    }


    @Test
    @DisplayName("보관 기간 24시간 지난 키만 삭제")
    void purgeExpired_deletesOnlyOldKeys() {
        // given - 25시간 전 키 하나, 23시간 전 키 하나
        guard.run(USER, "old", ENDPOINT, REQUEST, Result.class, this::process);
        guard.run(USER, "recent", ENDPOINT, REQUEST, Result.class, this::process);
        LocalDateTime now = LocalDateTime.now();
        age("old", now.minusHours(25));
        age("recent", now.minusHours(23));

        // when
        int deleted = guard.purgeExpired(now);

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findByUserIdAndKey(USER, "old")).isEmpty();
        assertThat(repository.findByUserIdAndKey(USER, "recent")).isPresent();
    }

    /** 감사 기능이 정한 생성 시각의 SQL 조정 */
    private void age(String key, LocalDateTime createdAt) {
        jdbcTemplate.update("UPDATE idempotency_records SET created_at = ? WHERE idempotency_key = ?", createdAt, key);
    }
    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
