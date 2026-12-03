package com.ims.inventory.repository;

import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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

    /** 파트너 삭제 전 참조 확인 */
    boolean existsByCounterpartyId(Long counterpartyId);

    /** 창고에 이 메모의 이력이 기준 시각 이후 있는지 */
    boolean existsByInventory_WarehouseIdAndMemoAndCreatedAtGreaterThanEqual(
            Long warehouseId, String memo, LocalDateTime from);
}
