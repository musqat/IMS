package com.ims.global.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 같은 요청이 두 번 와도 한 번만 처리
 * - 요청 헤더의 키 기준. 같은 키 재요청에 처음 응답 반환
 * - 같은 키에 다른 경로나 다른 본문이 오면 거부
 * - 키 저장과 처리를 한 트랜잭션으로. 처리 롤백 시 같은 키 재시도 가능
 * - 동시 도착한 같은 키는 키 테이블 UK로 한 번만 처리. 늦은 쪽은 먼저 커밋된 응답 수신
 * - 키 없는 요청은 기존대로 처리
 */
@Slf4j
@Component
public class IdempotencyGuard {

    public static final String HEADER = "Idempotency-Key";
    static final int MAX_KEY_LENGTH = 100;

    /** 키 보관 기간. 한참 뒤 재요청까지 포함 */
    static final Duration RETENTION = Duration.ofHours(24);

    private final IdempotencyRecordRepository repository;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public IdempotencyGuard(IdempotencyRecordRepository repository,
                            PlatformTransactionManager transactionManager,
                            ObjectMapper objectMapper) {
        this.repository = repository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.objectMapper = objectMapper;
    }

    /**
     * 키로 한 번만 처리
     *
     * @param endpoint 키를 쓴 경로. 다른 경로의 같은 키 재사용 거부
     * @param request  요청 본문. 다른 본문의 같은 키 재사용 거부
     * @param type     응답 복원 타입
     * @param action   실제 처리. 이 메서드의 트랜잭션에 참여
     */
    public <T> T run(Long userId, String key, String endpoint, Object request, Class<T> type, Supplier<T> action) {
        if (key == null || key.isBlank()) {
            return action.get();
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new ImsException(ErrorCode.INVALID_IDEMPOTENCY_KEY);
        }

        String requestHash = hash(request);

        Optional<T> replay = findReplay(userId, key, endpoint, requestHash, type);
        if (replay.isPresent()) {
            return replay.get();
        }

        try {
            return transactionTemplate.execute(status -> {
                IdempotencyRecord record = repository.saveAndFlush(IdempotencyRecord.start(userId, key, endpoint, requestHash));
                T result = action.get();
                record.complete(write(result));
                return result;
            });
        } catch (DataIntegrityViolationException e) {
            // 먼저 커밋된 같은 키의 응답 반환. 키가 없으면 처리 쪽 제약 위반
            return findReplay(userId, key, endpoint, requestHash, type).orElseThrow(() -> e);
        }
    }

    /** 보관 기간이 지난 키 삭제. 삭제 건수 반환 */
    @Transactional
    public int purgeExpired(LocalDateTime now) {
        return repository.deleteAllCreatedBefore(now.minus(RETENTION));
    }

    /** 저장된 응답. 같은 키를 다른 경로나 다른 본문에 쓰면 예외 */
    private <T> Optional<T> findReplay(Long userId, String key, String endpoint, String requestHash, Class<T> type) {
        return repository.findByUserIdAndKey(userId, key).map(record -> {
            if (!record.matches(endpoint, requestHash)) {
                throw new ImsException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return read(record.getResponseBody(), type);
        });
    }

    /** 요청 본문의 SHA-256 */
    private String hash(Object request) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(objectMapper.writeValueAsBytes(request));
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException e) {
            log.error("멱등 요청 직렬화 실패", e);
            throw new ImsException(ErrorCode.IDEMPOTENCY_RESPONSE_FAILED);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.error("멱등 응답 직렬화 실패 type={}", value.getClass().getSimpleName(), e);
            throw new ImsException(ErrorCode.IDEMPOTENCY_RESPONSE_FAILED);
        }
    }

    private <T> T read(String body, Class<T> type) {
        try {
            return objectMapper.readValue(body, type);
        } catch (JsonProcessingException e) {
            log.error("멱등 응답 역직렬화 실패 type={}", type.getSimpleName(), e);
            throw new ImsException(ErrorCode.IDEMPOTENCY_RESPONSE_FAILED);
        }
    }
}
