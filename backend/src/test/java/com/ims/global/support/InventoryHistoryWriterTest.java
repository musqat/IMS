package com.ims.global.support;

import com.ims.counterparty.entity.Counterparty;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.entity.InventoryHistory;
import com.ims.inventory.entity.InventoryHistoryType;
import com.ims.inventory.repository.InventoryHistoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class InventoryHistoryWriterTest {

    @InjectMocks
    private InventoryHistoryWriter inventoryHistoryWriter;

    @Mock
    private InventoryHistoryRepository inventoryHistoryRepository;

    private final Inventory inventory = Inventory.builder().id(1L).quantity(10).build();
    private final Counterparty counterparty = Counterparty.builder().id(10L).name("소매 채널").build();

    @ParameterizedTest
    @EnumSource(value = InventoryHistoryType.class, names = {"IN", "OUT"})
    @DisplayName("입고 · 출고 - 상대와 함께 저장")
    void save_inOut_withCounterparty(InventoryHistoryType type) {
        // when
        inventoryHistoryWriter.save(inventory, type, 5, "메모", counterparty);

        // then
        ArgumentCaptor<InventoryHistory> saved = ArgumentCaptor.forClass(InventoryHistory.class);
        then(inventoryHistoryRepository).should().save(saved.capture());
        assertThat(saved.getValue().getCounterparty()).isSameAs(counterparty);
        assertThat(saved.getValue().getType()).isEqualTo(type);
    }

    @ParameterizedTest
    @EnumSource(value = InventoryHistoryType.class, names = {"ADJUSTMENT", "PRODUCTION_DEDUCTION"})
    @DisplayName("실사 보정 · 결산 차감 - 상대가 오면 저장 거부")
    void save_otherTypes_withCounterparty_rejected(InventoryHistoryType type) {
        // when & then
        assertThatThrownBy(() -> inventoryHistoryWriter.save(inventory, type, -5, "메모", counterparty))
                .isInstanceOf(IllegalArgumentException.class);
        then(inventoryHistoryRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("상대 없이 저장 - 모든 타입 허용")
    void save_withoutCounterparty() {
        // when
        inventoryHistoryWriter.save(inventory, InventoryHistoryType.ADJUSTMENT, -5, "실사");

        // then
        ArgumentCaptor<InventoryHistory> saved = ArgumentCaptor.forClass(InventoryHistory.class);
        then(inventoryHistoryRepository).should().save(saved.capture());
        assertThat(saved.getValue().getCounterparty()).isNull();
        assertThat(saved.getValue().getDelta()).isEqualTo(-5);
    }
}
