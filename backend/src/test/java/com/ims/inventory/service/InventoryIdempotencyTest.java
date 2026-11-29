package com.ims.inventory.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.global.idempotency.IdempotencyGuard;
import com.ims.global.idempotency.IdempotencyRecordRepository;
import com.ims.global.security.JwtProvider;
import com.ims.inventory.dto.request.InboundRequest;
import com.ims.inventory.dto.request.OutboundRequest;
import com.ims.inventory.entity.Inventory;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.inventory.repository.InventoryRepository;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.BomRepository;
import com.ims.item.repository.ItemRepository;
import com.ims.production.dto.request.ProductionCreateRequest;
import com.ims.production.repository.ProductionRepository;
import com.ims.production.repository.SettlementRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 요청 키 통합 테스트 — 같은 요청 두 번에 재고 한 번 변동 여부, HTTP부터 DB까지
 * 확인 방법 : 컨트롤러에서 가드를 빼고 서비스를 바로 부르면 실패
 * 동시 요청은 ./gradlew concurrencyTestPg 로 실제 Postgres에서 한 번 더 실행
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryIdempotencyTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JwtProvider jwtProvider;

    @Autowired IdempotencyRecordRepository idempotencyRecordRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryHistoryRepository inventoryHistoryRepository;
    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired ItemRepository itemRepository;
    @Autowired BomRepository bomRepository;
    @Autowired SettlementRepository settlementRepository;
    @Autowired ProductionRepository productionRepository;

    private static final int INITIAL_STOCK = 10;

    private String token;
    private Long warehouseId;
    private Long itemId;
    private Long inventoryId;

    @BeforeEach
    void setUp() {
        idempotencyRecordRepository.deleteAll();
        settlementRepository.deleteAll();
        productionRepository.deleteAll();
        inventoryHistoryRepository.deleteAll();
        inventoryRepository.deleteAll();
        bomRepository.deleteAll();
        itemRepository.deleteAll();
        warehouseRepository.deleteAll();
        userRepository.deleteAll();

        User owner = userRepository.save(User.builder().email("idem@test.com").password("pw")
                .companyName("멱등").companyCode("IDEM01").build());
        Warehouse warehouse = warehouseRepository.save(Warehouse.builder().owner(owner).name("멱등창고").build());
        Item product = itemRepository.save(Item.builder()
                .owner(owner).itemCode("P-IDEM").name("멱등완성품").type(ItemType.PRODUCT).build());
        Inventory inventory = inventoryRepository.save(Inventory.builder()
                .warehouse(warehouse).item(product).quantity(INITIAL_STOCK).safetyStock(0).build());

        token = jwtProvider.generateAccessToken(owner.getId());
        warehouseId = warehouse.getId();
        itemId = product.getId();
        inventoryId = inventory.getId();
    }

    private MvcResult send(String path, Object body, String key) throws Exception {
        MockHttpServletRequestBuilder request = post(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (key != null) {
            request.header(IdempotencyGuard.HEADER, key);
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult outbound(int quantity, String key) throws Exception {
        return send("/api/v1/warehouses/" + warehouseId + "/inventories/" + itemId + "/out",
                new OutboundRequest(quantity, null), key);
    }

    private int currentStock() {
        return inventoryRepository.findById(inventoryId).orElseThrow().getQuantity();
    }

    @Test
    @DisplayName("같은 키 출고 두 번 - 재고 한 번만 감소, 같은 응답")
    void sameKey_outboundTwice_deductsOnce() throws Exception {
        // when
        MvcResult first = outbound(3, "out-1");
        MvcResult second = outbound(3, "out-1");

        // then
        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK - 3);
        assertThat(inventoryHistoryRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키 다른 수량 - 409, 재고 한 번만 감소")
    void sameKey_otherQuantity_conflict() throws Exception {
        // when
        outbound(3, "out-1");
        MvcResult second = outbound(5, "out-1");

        // then
        assertThat(second.getResponse().getStatus()).isEqualTo(409);
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK - 3);
        assertThat(inventoryHistoryRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 키 - 각각 처리")
    void differentKeys_outboundTwice_deductsTwice() throws Exception {
        // when
        outbound(3, "out-1");
        outbound(3, "out-2");

        // then
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK - 6);
    }

    @Test
    @DisplayName("키 없음 - 기존대로 매번 처리")
    void noKey_outboundTwice_deductsTwice() throws Exception {
        // when
        outbound(3, null);
        outbound(3, null);

        // then
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK - 6);
        assertThat(idempotencyRecordRepository.count()).isZero();
    }

    @Test
    @DisplayName("재고 부족으로 실패한 키 - 입고 뒤 같은 키 재시도 처리")
    void failedKey_canBeRetried() throws Exception {
        // given - 재고 10에 15 출고 실패
        MvcResult failed = outbound(15, "out-1");
        send("/api/v1/warehouses/" + warehouseId + "/inventories/" + itemId + "/in",
                new InboundRequest(10, null), "in-1");

        // when
        MvcResult retried = outbound(15, "out-1");

        // then
        assertThat(failed.getResponse().getStatus()).isEqualTo(400);
        assertThat(retried.getResponse().getStatus()).isEqualTo(200);
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK + 10 - 15);
    }

    @Test
    @DisplayName("같은 키 생산 기록 등록 두 번 - 한 건만 생성")
    void sameKey_createProductionTwice_createsOnce() throws Exception {
        // given
        ProductionCreateRequest request = new ProductionCreateRequest(itemId, 5);

        // when
        MvcResult first = send("/api/v1/warehouses/" + warehouseId + "/productions", request, "prod-1");
        MvcResult second = send("/api/v1/warehouses/" + warehouseId + "/productions", request, "prod-1");

        // then
        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(second.getResponse().getStatus()).isEqualTo(201);
        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(productionRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키 동시 다섯 번 - 재고 한 번만 감소")
    void sameKey_concurrentOutbound_deductsOnce() throws Exception {
        // given
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> statuses = new ArrayList<>();

        // when
        for (int i = 0; i < threads; i++) {
            statuses.add(pool.submit(() -> {
                start.await();
                return outbound(3, "out-1").getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> results = new ArrayList<>();
        for (Future<Integer> status : statuses) {
            results.add(status.get(20, TimeUnit.SECONDS));
        }
        pool.shutdown();

        // then
        assertThat(results).containsOnly(200);
        assertThat(currentStock()).isEqualTo(INITIAL_STOCK - 3);
        assertThat(inventoryHistoryRepository.count()).isEqualTo(1);
    }
}
