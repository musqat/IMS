package com.ims.global.idempotency;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 처리한 요청 키와 그 응답
 * - 키는 사용자별 구분. 다른 회사의 같은 키와 응답 공유 없음
 * - 처리와 같은 트랜잭션에 저장. 처리 롤백 시 키도 함께 롤백
 */
@Entity
@Table(
        name = "idempotency_records",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_idempotency_records_user_key", columnNames = {"user_id", "idempotency_key"}),
        // 자정 배치의 보관 기간 지난 키 삭제
        indexes = @Index(name = "idx_idempotency_records_created", columnList = "created_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class IdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "idempotency_key", nullable = false, length = IdempotencyGuard.MAX_KEY_LENGTH)
    private String key;

    /** 키를 쓴 경로. 다른 경로의 같은 키 재사용 거부 */
    @Column(nullable = false, length = 200)
    private String endpoint;

    /** 처음 요청 본문의 SHA-256. 같은 키의 다른 본문 거부 */
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    /** 처음 응답의 data를 JSON으로 */
    @Column(columnDefinition = "text")
    private String responseBody;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 처리 전 키 선점 */
    public static IdempotencyRecord start(Long userId, String key, String endpoint, String requestHash) {
        return IdempotencyRecord.builder()
                .userId(userId)
                .key(key)
                .endpoint(endpoint)
                .requestHash(requestHash)
                .build();
    }

    /** 처음 요청과 경로 · 본문이 같은지 */
    public boolean matches(String endpoint, String requestHash) {
        return this.endpoint.equals(endpoint) && this.requestHash.equals(requestHash);
    }

    /** 처리 결과 기록 */
    public void complete(String responseBody) {
        this.responseBody = responseBody;
    }
}
