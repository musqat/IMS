package com.ims.inventory.repository;

import com.ims.inventory.dto.response.CounterpartySummaryRow;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface InventoryHistoryRepository extends JpaRepository<InventoryHistory, Long> {

    /** 품목 이력. 응답이 상대 이름을 읽으므로 함께 로딩 */
    @EntityGraph(attributePaths = "counterparty")
    Page<InventoryHistory> findAllByInventoryId(Long inventoryId, Pageable pageable);

    /** 창고 전체 이력을 타입·기간으로 조회 */
    @EntityGraph(attributePaths = {"inventory", "inventory.item", "counterparty"})
    List<InventoryHistory> findAllByInventory_WarehouseIdAndTypeInAndCreatedAtBetween(
            Long warehouseId,
            List<InventoryHistoryType> types,
            LocalDateTime from,
            LocalDateTime to
    );

    /**
     * 창고의 입고 · 출고를 상대 파트너별로 합산. 상대 없는 이력은 ID가 null인 한 줄
     * 기간은 from 이상 to 미만
     */
    @Query("""
            SELECT new com.ims.inventory.dto.response.CounterpartySummaryRow(
                c.id, c.name,
                COALESCE(SUM(CASE WHEN h.type = com.ims.inventory.entity.InventoryHistoryType.IN THEN h.delta ELSE 0 END), 0L),
                COALESCE(SUM(CASE WHEN h.type = com.ims.inventory.entity.InventoryHistoryType.OUT THEN -h.delta ELSE 0 END), 0L),
                COUNT(h))
            FROM InventoryHistory h LEFT JOIN h.counterparty c
            WHERE h.inventory.warehouse.id = :warehouseId
              AND h.type IN (com.ims.inventory.entity.InventoryHistoryType.IN, com.ims.inventory.entity.InventoryHistoryType.OUT)
              AND h.createdAt >= :from AND h.createdAt < :to
            GROUP BY c.id, c.name
            """)
    List<CounterpartySummaryRow> summarizeByCounterparty(
            @Param("warehouseId") Long warehouseId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** 파트너 삭제 전 참조 확인 */
    boolean existsByCounterpartyId(Long counterpartyId);

    /** 창고에 이 메모의 이력이 기준 시각 이후 있는지 */
    boolean existsByInventory_WarehouseIdAndMemoAndCreatedAtGreaterThanEqual(
            Long warehouseId, String memo, LocalDateTime from);
}
