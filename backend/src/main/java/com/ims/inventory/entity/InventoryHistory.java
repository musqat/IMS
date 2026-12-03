package com.ims.inventory.entity;

import com.ims.counterparty.entity.Counterparty;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "inventory_histories",
        // 창고 기간 이력 조회의 재고별 기간 범위
        indexes = @Index(name = "idx_inventory_histories_inventory_created", columnList = "inventory_id, created_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class InventoryHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_id", nullable = false)
    private Inventory inventory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InventoryHistoryType type;

    /**
     * 변화량: 입고=양수, 출고/차감=음수
     * ADJUSTMENT는 newQty - oldQty (음수 가능)
     */
    @Column(nullable = false)
    private int delta;

    private String memo;

    /** 입고처 · 출고처. 입고 · 출고 이력에만 값 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counterparty_id")
    private Counterparty counterparty;

    @CreatedDate
    private LocalDateTime createdAt;


}
