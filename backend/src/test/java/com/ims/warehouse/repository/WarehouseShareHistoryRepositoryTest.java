package com.ims.warehouse.repository;

import com.ims.global.config.JpaAuditingConfig;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import com.ims.warehouse.entity.WarehouseShareHistory;
import com.ims.warehouse.entity.WarehouseShareHistory.ShareAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaAuditingConfig.class)
class WarehouseShareHistoryRepositoryTest {

    @Autowired
    private WarehouseShareHistoryRepository warehouseShareHistoryRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private UserRepository userRepository;

    private User owner;
    private User guest;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.builder()
                .email("owner@test.com").password("pw").companyName("A사").companyCode("1000000001").build());
        guest = userRepository.save(User.builder()
                .email("guest@test.com").password("pw").companyName("B사").companyCode("2000000002").build());
        warehouse = warehouseRepository.save(
                Warehouse.builder().owner(owner).name("서울 창고").location("서울").build());
    }

    private void record(Warehouse target, ShareAction action) {
        warehouseShareHistoryRepository.save(WarehouseShareHistory.builder()
                .warehouse(target).target(guest).action(action)
                .permission(SharePermission.VIEW).actor(owner).build());
    }

    @Test
    @DisplayName("창고 이력 조회 - 최근 순 50건까지")
    void findTop50_newestFirst() {
        // given - 55건 중 마지막이 회수
        for (int i = 0; i < 54; i++) {
            record(warehouse, ShareAction.GRANT);
        }
        record(warehouse, ShareAction.REVOKE);

        // when
        List<WarehouseShareHistory> result =
                warehouseShareHistoryRepository.findTop50ByWarehouseIdOrderByIdDesc(warehouse.getId());

        // then
        assertThat(result).hasSize(50);
        assertThat(result.get(0).getAction()).isEqualTo(ShareAction.REVOKE);
        assertThat(result.get(0).getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("창고 이력 삭제 - 해당 창고 이력만 삭제")
    void deleteAllByWarehouseId_onlyThatWarehouse() {
        // given
        Warehouse other = warehouseRepository.save(
                Warehouse.builder().owner(owner).name("부산 창고").location("부산").build());
        record(warehouse, ShareAction.GRANT);
        record(other, ShareAction.GRANT);

        // when
        warehouseShareHistoryRepository.deleteAllByWarehouseId(warehouse.getId());

        // then
        assertThat(warehouseShareHistoryRepository.findAll())
                .singleElement()
                .satisfies(h -> assertThat(h.getWarehouse().getId()).isEqualTo(other.getId()));
    }
}
