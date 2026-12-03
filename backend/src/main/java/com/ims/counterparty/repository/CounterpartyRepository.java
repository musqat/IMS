package com.ims.counterparty.repository;

import com.ims.counterparty.entity.Counterparty;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CounterpartyRepository extends JpaRepository<Counterparty, Long> {

    /** 주인의 목록, 이름순 */
    @EntityGraph(attributePaths = "linkedUser")
    List<Counterparty> findAllByOwnerIdOrderByNameAsc(Long ownerId);

    /** 주인의 줄 하나. 남의 줄은 없는 것으로 취급 */
    Optional<Counterparty> findByIdAndOwnerId(Long id, Long ownerId);

    Optional<Counterparty> findByOwnerIdAndName(Long ownerId, String name);

    Optional<Counterparty> findByOwnerIdAndLinkedUserId(Long ownerId, Long linkedUserId);

    boolean existsByOwnerIdAndName(Long ownerId, String name);

    boolean existsByOwnerIdAndLinkedUserId(Long ownerId, Long linkedUserId);
}
