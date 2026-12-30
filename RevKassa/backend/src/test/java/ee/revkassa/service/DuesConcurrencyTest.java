package ee.revkassa.service;

import ee.revkassa.controller.admin.dues.dto.DuesCreateRequestDto;
import ee.revkassa.controller.admin.dues.dto.DuesRowRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ConflictException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.testdata.TestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B61: a double click on "Lisa liikmemaksud" with real commits (no test transaction): the fees are added once.
 * In its own city; removes its own rows afterwards.
 */
@SpringBootTest
@Import(TestData.class)
class DuesConcurrencyTest {

    private static final int THREADS = 6;

    @Autowired
    private DuesService duesService;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private TransactionTemplate transactionTemplate;

    private Long cityId;
    private Long levelId;
    private Long memberId;

    @BeforeEach
    void createCityWithOneMember() {
        transactionTemplate.executeWithoutResult(status -> {
            City city = testData.city("Paralleellinn " + UUID.randomUUID(), true);
            Organisation organisation = new Organisation();
            organisation.setCity(city);
            entityManager.persist(organisation);
            MembershipLevel level = new MembershipLevel();
            level.setName("Paralleeltase " + UUID.randomUUID());
            level.setSortOrder(100);
            level.setActive(true);
            level.setPaysDues(true);
            level.setCreatedAt(OffsetDateTime.now());
            entityManager.persist(level);
            Member member = testData.member("parallel-dues-" + UUID.randomUUID() + "@example.org", "parallel-dues-hmac-" + UUID.randomUUID());
            member.setHomeCity(city);
            member.setLevel(level);
            cityId = city.getId();
            levelId = level.getId();
            memberId = member.getId();
        });
    }

    @AfterEach
    void removeRows() {
        transactionTemplate.executeWithoutResult(status -> {
            delete("delete from AccountEntry e where e.member.id = :id", memberId);
            delete("delete from Claim c where c.member.id = :id", memberId);
            delete("delete from AuditLog a where a.actor.id = :id", memberId);
            delete("delete from Member m where m.id = :id", memberId);
            delete("delete from MembershipLevel l where l.id = :id", levelId);
            delete("delete from Organisation o where o.city.id = :id", cityId);
            delete("delete from City c where c.id = :id", cityId);
        });
    }

    @Test
    void sameFeesAddedInParallel_areAddedOnce() throws Exception {
        List<Boolean> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return addOnce();
                }));
            }
            start.countDown();
            for (Future<Boolean> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
        }

        assertThat(results).containsOnlyOnce(true);
        Long claimCount = transactionTemplate.execute(status -> entityManager
                .createQuery("select count(c) from Claim c where c.member.id = :id", Long.class)
                .setParameter("id", memberId).getSingleResult());
        assertThat(claimCount).isOne();
    }

    private boolean addOnce() {
        DuesRowRequestDto row = new DuesRowRequestDto();
        row.setMemberId(memberId);
        row.setAmountCents(1500L);
        DuesCreateRequestDto request = new DuesCreateRequestDto();
        request.setDate(LocalDate.of(2099, 3, 1));
        request.setRows(List.of(row));
        try {
            duesService.addDues(cityId, request, memberId);
            return true;
        } catch (ConflictException e) {
            assertThat(e.getError()).isEqualTo(Error.DUES_ALREADY_ADDED);
            return false;
        }
    }

    private void delete(String jpql, Long id) {
        entityManager.createQuery(jpql).setParameter("id", id).executeUpdate();
    }
}
