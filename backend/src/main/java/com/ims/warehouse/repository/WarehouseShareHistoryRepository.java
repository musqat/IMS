package com.ims.warehouse.repository;

import com.ims.warehouse.entity.WarehouseShareHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.util.List;

public interface WarehouseShareHistoryRepository extends JpaRepository<WarehouseShareHistory, Long> {

    /** 창고의 최근 이력 50건. 두 회사 이름까지 함께 조회 */
    @EntityGraph(attributePaths = {"target", "actor"})
    List<WarehouseShareHistory> findTop50ByWarehouseIdOrderByIdDesc(Long warehouseId);

    /** 창고 삭제 시 함께 삭제 */
    @Modifying
    void deleteAllByWarehouseId(Long warehouseId);
}
