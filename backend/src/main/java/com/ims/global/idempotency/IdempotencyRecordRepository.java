package com.ims.global.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByUserIdAndKey(Long userId, String key);

    /** 기준 시각 이전 키의 일괄 삭제 */
    @Modifying
    @Query("DELETE FROM IdempotencyRecord r WHERE r.createdAt < :before")
    int deleteAllCreatedBefore(@Param("before") LocalDateTime before);
}
