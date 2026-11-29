package com.ims.warehouse.repository;

import com.ims.warehouse.entity.WarehouseShare;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.util.List;
import java.util.Optional;

public interface WarehouseShareRepository extends JpaRepository<WarehouseShare, Long> {

    /**
     * 공유받은 창고 목록 전체 조회
     * - WarehouseShareResponse가 창고 소유자와 sharedWith의 회사명을 모두 읽는다
     */
    @EntityGraph(attributePaths = {"warehouse", "warehouse.owner", "sharedWith"})
    List<WarehouseShare> findAllBySharedWithId(Long sharedWithId);

    /** 한 소유자가 한 회사에 준 공유 전체. 파트너 해제 이력용 */
    @EntityGraph(attributePaths = {"warehouse", "sharedWith"})
    List<WarehouseShare> findAllByWarehouseOwnerIdAndSharedWithId(Long warehouseOwnerId, Long sharedWithId);

    /** 창고의 현재 공유 전체. 응답이 소유자와 공유받은 회사 이름을 함께 조회 */
    @EntityGraph(attributePaths = {"warehouse", "warehouse.owner", "sharedWith"})
    List<WarehouseShare> findAllByWarehouseId(Long warehouseId);

    /** 특정 창고에 대한 특정 User의 공유 권한 조회 */
    Optional<WarehouseShare> findByWarehouseIdAndSharedWithId(Long warehouseId, Long sharedWithId);

    /**
     * 파트너십 해제 시 공유 정리 — warehouse.owner.id + sharedWith.id 기준 삭제
     * PartnershipService에서 양방향(A→B, B→A) 두 번 호출
     */
    @Modifying
    void deleteByWarehouseOwnerIdAndSharedWithId(Long warehouseOwnerId, Long sharedWithId);

    /**
     * 창고의 공유 설정 일괄 삭제
     * - 창고가 사라지면 그 창고의 공유도 의미가 없다
     */
    @Modifying
    void deleteAllByWarehouseId(Long warehouseId);
}
