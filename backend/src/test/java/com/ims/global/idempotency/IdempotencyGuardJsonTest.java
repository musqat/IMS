package com.ims.global.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/** 멱등 응답 직렬화 · 역직렬화 실패의 오류 코드 */
@ExtendWith(MockitoExtension.class)
class IdempotencyGuardJsonTest {

    @Mock IdempotencyRecordRepository repository;
    @Mock PlatformTransactionManager transactionManager;
    @Mock ObjectMapper objectMapper;

    private IdempotencyGuard guard;

    private static final String ENDPOINT = "/api/v1/warehouses/1/inventories/1/out";

    @BeforeEach
    void setUp() {
        guard = new IdempotencyGuard(repository, transactionManager, objectMapper);
    }

    private static JsonProcessingException jsonFailure() {
        return new JsonProcessingException("깨진 JSON") {};
    }

    @Test
    @DisplayName("처리 결과 직렬화 실패 - IDEMPOTENCY_RESPONSE_FAILED")
    void writeFailure() throws Exception {
        // given
        given(transactionManager.getTransaction(any())).willReturn(mock(TransactionStatus.class));
        given(repository.findByUserIdAndKey(1L, "key-1")).willReturn(Optional.empty());
        given(repository.saveAndFlush(any())).willAnswer(i -> i.getArgument(0));
        given(objectMapper.writeValueAsString(any())).willThrow(jsonFailure());

        // when · then
        assertThatThrownBy(() -> guard.run(1L, "key-1", ENDPOINT, String.class, () -> "처리"))
                .isInstanceOf(ImsException.class)
                .extracting(e -> ((ImsException) e).getErrorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_RESPONSE_FAILED);
    }

    @Test
    @DisplayName("저장된 응답 역직렬화 실패 - IDEMPOTENCY_RESPONSE_FAILED")
    void readFailure() throws Exception {
        // given
        IdempotencyRecord record = IdempotencyRecord.start(1L, "key-1", ENDPOINT);
        record.complete("{깨진");
        given(repository.findByUserIdAndKey(1L, "key-1")).willReturn(Optional.of(record));
        given(objectMapper.readValue(anyString(), any(Class.class))).willThrow(jsonFailure());

        // when · then
        assertThatThrownBy(() -> guard.run(1L, "key-1", ENDPOINT, String.class, () -> "처리"))
                .isInstanceOf(ImsException.class)
                .extracting(e -> ((ImsException) e).getErrorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_RESPONSE_FAILED);
    }
}
