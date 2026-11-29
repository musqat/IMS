package com.ims.global.support;

import com.ims.global.config.JpaAuditingConfig;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.entity.WarehouseShare.SharePermission;
import com.ims.warehouse.entity.WarehouseShareHistory;
import com.ims.warehouse.entity.WarehouseShareHistory.ShareAction;
import com.ims.warehouse.repository.WarehouseRepository;
import com.ims.warehouse.repository.WarehouseShareHistoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import({JpaAuditingConfig.class, ShareHistoryWriter.class})
class ShareHistoryWriterTest {

    @Autowired ShareHistoryWriter shareHistoryWriter;
    @Autowired WarehouseShareHistoryRepository warehouseShareHistoryRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired UserRepository userRepository;

    @Test
    @DisplayName("권한 변경 기록 - 받은 회사 · 일으킨 회사 · 생성 시각 포함")
    void record_savesHistory() {
        // given
        User owner = userRepository.save(User.builder()
                .email("owner@test.com").password("pw").companyName("A사").companyCode("1000000001").build());
        User guest = userRepository.save(User.builder()
                .email("guest@test.com").password("pw").companyName("B사").companyCode("2000000002").build());
        Warehouse warehouse = warehouseRepository.save(
                Warehouse.builder().owner(owner).name("서울 창고").location("서울").build());

        // when
        shareHistoryWriter.record(warehouse, guest, ShareAction.CHANGE, SharePermission.FULL, owner);

        // then
        WarehouseShareHistory saved = warehouseShareHistoryRepository.findAll().get(0);
        assertThat(saved.getTarget().getId()).isEqualTo(guest.getId());
        assertThat(saved.getActor().getId()).isEqualTo(owner.getId());
        assertThat(saved.getAction()).isEqualTo(ShareAction.CHANGE);
        assertThat(saved.getPermission()).isEqualTo(SharePermission.FULL);
        assertThat(saved.getCreatedAt()).isNotNull();
    }
}
