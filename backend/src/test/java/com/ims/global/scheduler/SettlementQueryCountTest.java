package com.ims.global.scheduler;

import com.ims.inventory.entity.Inventory;
import com.ims.inventory.repository.InventoryHistoryRepository;
import com.ims.inventory.repository.InventoryRepository;
import com.ims.item.entity.Bom;
import com.ims.item.entity.Item;
import com.ims.item.entity.ItemType;
import com.ims.item.repository.BomRepository;
import com.ims.item.repository.ItemRepository;
import com.ims.production.entity.ProductionRecord;
import com.ims.production.entity.ProductionStatus;
import com.ims.production.repository.ProductionRepository;
import com.ims.production.repository.SettlementRepository;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import com.ims.warehouse.entity.Warehouse;
import com.ims.warehouse.repository.WarehouseRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 자정 결산 배치의 쿼리 수 측정 — 건수와 BOM 크기를 늘려 어디서 쿼리가 느는지 본다
 * 확인 방법 : 결산에서 부품 재고를 하나씩 조회하게 바꾸면 실패한다
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
class SettlementQueryCountTest {

    @MockitoBean RedisConnectionFactory redisConnectionFactory;
    @MockitoBean ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @Autowired JobLauncher jobLauncher;
    @Autowired Job settlementJob;
    @Autowired EntityManagerFactory emf;

    @Autowired UserRepository userRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired ItemRepository itemRepository;
    @Autowired BomRepository bomRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryHistoryRepository inventoryHistoryRepository;
    @Autowired ProductionRepository productionRepository;
    @Autowired SettlementRepository settlementRepository;

    @BeforeEach
    void setUp() {
        settlementRepository.deleteAll();
        productionRepository.deleteAll();
        inventoryHistoryRepository.deleteAll();
        inventoryRepository.deleteAll();
        bomRepository.deleteAll();
        itemRepository.deleteAll();
        warehouseRepository.deleteAll();
        userRepository.deleteAll();
    }

    /** 완성품 하나, 부품 parts 개, 생산 기록 records 건. 재고를 넉넉히 넣어 전부 SUCCESS로 끝나게 한다 */
    private void seed(int records, int parts) {
        User owner = userRepository.save(User.builder()
                .email("sq@test.com").password("pw").companyName("측정").companyCode("SQ001").build());
        Warehouse warehouse = warehouseRepository.save(Warehouse.builder().owner(owner).name("측정창고").build());
        Item product = itemRepository.save(Item.builder()
                .owner(owner).itemCode("PROD").name("완성품").type(ItemType.PRODUCT).build());
        for (int c = 0; c < parts; c++) {
            Item part = itemRepository.save(Item.builder()
                    .owner(owner).itemCode("PART-" + c).name("부품" + c).type(ItemType.PART).build());
            bomRepository.save(Bom.builder().parent(product).child(part).quantity(1).build());
            inventoryRepository.save(Inventory.builder()
                    .warehouse(warehouse).item(part).quantity(1_000_000).safetyStock(0).build());
        }
        for (int r = 0; r < records; r++) {
            productionRepository.save(ProductionRecord.builder()
                    .warehouse(warehouse).item(product).quantity(1).status(ProductionStatus.PENDING).build());
        }
    }

    /** 배치 한 번에 나간 JDBC 문장 수 */
    private long runBatch() throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        jobLauncher.run(settlementJob, new JobParametersBuilder()
                .addLong("run", System.nanoTime()).toJobParameters());
        return stats.getPrepareStatementCount();
    }

    /** 생산 기록 한 건을 결산하는 데 든 쿼리 수. 대상 조회처럼 건수와 무관한 몫은 뺀다 */
    private long perRecord(int records, int parts) throws Exception {
        setUp();
        seed(0, parts);
        long overhead = runBatch();

        setUp();
        seed(records, parts);
        long total = runBatch();
        return (total - overhead) / records;
    }

    @Test
    @DisplayName("결산 배치 - 생산 기록이 10건에서 50건으로 늘어도 건당 쿼리 수가 같다")
    void perRecordQueryCount_isFlatOverRecordCount() throws Exception {
        // given · when
        long withTen = perRecord(10, 3);
        long withFifty = perRecord(50, 3);

        System.out.printf("[측정] 결산 건당 쿼리  10건=%d  50건=%d%n", withTen, withFifty);

        // then
        assertThat(withFifty).isEqualTo(withTen);
    }

    @Test
    @DisplayName("결산 배치 - 부품이 늘면 부품마다 쓰기 두 개만 늘고 조회는 늘지 않는다")
    void perRecordQueryCount_growsOnlyByWritesPerPart() throws Exception {
        // given · when
        long withThreeParts = perRecord(10, 3);
        long withThirtyParts = perRecord(10, 30);

        System.out.printf("[측정] 결산 건당 쿼리  부품 3개=%d  부품 30개=%d%n", withThreeParts, withThirtyParts);

        // then - 부품 하나에 이력 INSERT 하나, 재고 UPDATE 하나
        assertThat(withThirtyParts - withThreeParts).isEqualTo(2L * (30 - 3));
    }
}
