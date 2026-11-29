package com.ims.warehouse.entity;

import com.ims.user.entity.User;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 창고 공유 권한 변경 이력
 * - append-only. 현재 상태만 든 공유 설정의 지난 변경 보관
 */
@Entity
@Table(
        name = "warehouse_share_histories",
        // 창고별 최근 이력 조회 · 창고 삭제 시 일괄 삭제
        indexes = @Index(name = "idx_warehouse_share_histories_warehouse", columnList = "warehouse_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class WarehouseShareHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    /** 권한을 받거나 잃은 회사 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_id", nullable = false)
    private User target;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ShareAction action;

    /** 부여 · 변경은 새 권한, 회수는 잃은 권한 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SharePermission permission;

    /** 변경을 일으킨 회사 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id", nullable = false)
    private User actor;

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime createdAt;

    public enum ShareAction {
        /** 새로 공유 */
        GRANT,
        /** 권한 변경 */
        CHANGE,
        /** 소유자가 회수 */
        REVOKE,
        /** 파트너 관계 종료로 함께 회수 */
        PARTNERSHIP_ENDED
    }
}
