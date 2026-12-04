package com.ims.global.demo;

import com.ims.global.config.DemoSeeder;
import com.ims.inventory.dto.request.AdjustRequest;
import com.ims.inventory.dto.request.InboundRequest;
import com.ims.inventory.dto.request.OutboundRequest;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.inventory.repository.InventoryRepository;
import com.ims.inventory.service.InventoryService;
import com.ims.item.entity.ItemType;
import com.ims.production.dto.request.ProductionCreateRequest;
import com.ims.production.service.ProductionService;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * 데모 계정의 하루치 거래 생성 — 부품 보충 · 완성품 출고 · 생산 등록 · 가끔 실사 보정
 * 입고처 · 출고처는 시드의 파트너 이름을 날짜에 따라 번갈아 사용
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoActivityGenerator {

    static final String MEMO = "데모 자동 거래";
    static final String WAREHOUSE_NAME = "서울 조립창고";
    static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    /** 부품을 대는 파트너와 완성품을 받는 파트너. 시드의 파트너 목록 이름과 같음 */
    static final List<String> SUPPLIERS = List.of("비전전자", "씨메카닉스");
    static final List<String> CUSTOMERS = List.of("이스마트코리아(주)", "소매 채널", "온라인몰");

    private final UserRepository userRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryHistoryRepository inventoryHistoryRepository;
    private final InventoryService inventoryService;
    private final ProductionService productionService;

    /** 오늘 데모 거래가 없으면 하루치 생성 */
    @Transactional
    public boolean generateToday() {
        return generate(LocalDate.now(ZONE));
    }

    /** 날짜를 난수 시드로 써 같은 날은 같은 거래. 그날 거래가 이미 있으면 건너뜀 */
    @Transactional
    public boolean generate(LocalDate day) {
        Optional<Warehouse> found = findDemoWarehouse();
        if (found.isEmpty() || alreadyGenerated(found.get().getId(), day)) {
            return false;
        }
        Warehouse warehouse = found.get();
        Long userId = warehouse.getOwner().getId();
        Random random = new Random(day.toEpochDay());

        List<Inventory> inventories = new ArrayList<>(inventoryRepository.findAllByWarehouseId(warehouse.getId()));
        inventories.sort(Comparator.comparing(Inventory::getId));
        List<Inventory> products = inventories.stream().filter(this::isProduct).toList();
        List<Inventory> parts = inventories.stream().filter(inv -> !isProduct(inv)).toList();

        int moves = restockParts(userId, warehouse.getId(), parts, random, day)
                + shipProducts(userId, warehouse.getId(), products, random, day)
                + adjustOnePart(userId, warehouse.getId(), parts, random);
        if (moves == 0 && !parts.isEmpty()) {
            Inventory part = parts.get(random.nextInt(parts.size()));
            inbound(userId, warehouse.getId(), part, Math.max(1, part.getSafetyStock()), pick(SUPPLIERS, day, 0));
        }
        registerProduction(userId, warehouse.getId(), products, random);
        log.info("[DemoActivity] {} 데모 거래 생성", day);
        return true;
    }

    private Optional<Warehouse> findDemoWarehouse() {
        return userRepository.findByEmail(DemoSeeder.MAIN_EMAIL)
                .flatMap(user -> warehouseRepository.findAllByOwnerIdAndActiveTrue(user.getId()).stream()
                        .filter(w -> WAREHOUSE_NAME.equals(w.getName()))
                        .findFirst());
    }

    /** 그날 0시(서울) 이후 데모 메모 이력이 있으면 생성 끝 */
    private boolean alreadyGenerated(Long warehouseId, LocalDate day) {
        LocalDateTime from = day.atStartOfDay(ZONE).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        return inventoryHistoryRepository.existsByInventory_WarehouseIdAndMemoAndCreatedAtGreaterThanEqual(
                warehouseId, MEMO, from);
    }

    private boolean isProduct(Inventory inventory) {
        return inventory.getItem().getType() == ItemType.PRODUCT;
    }

    /** 안전재고 미만은 안전재고의 3배 안팎까지 채우고, 나머지는 30% 확률로 소량 보충 */
    private int restockParts(Long userId, Long warehouseId, List<Inventory> parts, Random random, LocalDate day) {
        int moves = 0;
        for (Inventory part : parts) {
            int safety = part.getSafetyStock();
            if (safety <= 0) {
                continue;
            }
            int amount = 0;
            if (part.getQuantity() < safety) {
                amount = safety * 3 - part.getQuantity() + random.nextInt(safety);
            } else if (random.nextInt(100) < 30) {
                amount = safety / 2 + random.nextInt(safety);
            }
            if (amount > 0) {
                inbound(userId, warehouseId, part, amount, pick(SUPPLIERS, day, moves));
                moves++;
            }
        }
        return moves;
    }

    /** 재고 있는 완성품 1~3개를 재고의 10~30%만큼 출고 */
    private int shipProducts(Long userId, Long warehouseId, List<Inventory> products, Random random, LocalDate day) {
        List<Inventory> inStock = new ArrayList<>(products.stream().filter(inv -> inv.getQuantity() > 0).toList());
        Collections.shuffle(inStock, random);
        int count = Math.min(inStock.size(), 1 + random.nextInt(3));
        for (int i = 0; i < count; i++) {
            Inventory product = inStock.get(i);
            int percent = 10 + random.nextInt(21);
            int amount = Math.max(1, product.getQuantity() * percent / 100);
            inventoryService.adjustOut(userId, warehouseId, product.getItem().getId(),
                    new OutboundRequest(amount, MEMO, null, pick(CUSTOMERS, day, i)));
        }
        return count;
    }

    /** 10% 확률로 부품 하나를 ±1~3 실사 보정 */
    private int adjustOnePart(Long userId, Long warehouseId, List<Inventory> parts, Random random) {
        if (parts.isEmpty() || random.nextInt(100) >= 10) {
            return 0;
        }
        Inventory part = parts.get(random.nextInt(parts.size()));
        int delta = (1 + random.nextInt(3)) * (random.nextBoolean() ? 1 : -1);
        int target = Math.max(0, part.getQuantity() + delta);
        if (target == part.getQuantity()) {
            return 0;
        }
        inventoryService.adjust(userId, warehouseId, part.getItem().getId(), new AdjustRequest(target, MEMO));
        return 1;
    }

    /** 완성품 1~2개를 10~40개씩 생산 등록. 다음 자정 결산이 처리 */
    private void registerProduction(Long userId, Long warehouseId, List<Inventory> products, Random random) {
        List<Inventory> candidates = new ArrayList<>(products);
        Collections.shuffle(candidates, random);
        int count = Math.min(candidates.size(), random.nextInt(100) < 70 ? 1 : 2);
        for (Inventory product : candidates.subList(0, count)) {
            productionService.createRecord(userId, warehouseId,
                    new ProductionCreateRequest(product.getItem().getId(), 10 + random.nextInt(31)));
        }
    }

    private void inbound(Long userId, Long warehouseId, Inventory inventory, int amount, String supplier) {
        inventoryService.adjustIn(userId, warehouseId, inventory.getItem().getId(),
                new InboundRequest(amount, MEMO, null, supplier));
    }

    /** 날짜와 그날 몇 번째 거래인지로 이름을 번갈아 고름. 거래량을 정하는 난수 순서는 그대로 */
    private String pick(List<String> names, LocalDate day, int index) {
        return names.get(Math.floorMod(day.toEpochDay() + index, names.size()));
    }
}
