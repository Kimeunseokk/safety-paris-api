package com.safetyparis.safetyparis_api.service;

import com.safetyparis.safetyparis_api.entity.Report;
import com.safetyparis.safetyparis_api.entity.User;
import com.safetyparis.safetyparis_api.repository.MarkerRepository;
import com.safetyparis.safetyparis_api.repository.ReportRepository;
import com.safetyparis.safetyparis_api.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

// 같은 제보를 동시에 승인해도 1건만 성공하고 마커가 1개만 생기는지 검증 (락이 없으면 마커가 중복 생성되어 실패).
// @Transactional을 붙이지 않음 - 스레드마다 각자 트랜잭션으로 실제 커밋해야 경합이 생기기 때문.
// 대신 실제 DB에 데이터가 남으므로 @AfterEach에서 이 테스트가 만든 것만 지움
@SpringBootTest
class ReportApproveConcurrencyTest {
    @Autowired ReportService reportService;
    @Autowired ReportRepository reportRepository;
    @Autowired MarkerRepository markerRepository;
    @Autowired UserRepository userRepository;

    // 이 테스트가 만든 데이터를 정리할 때 구분하는 표식
    private final String tag = "concurrency-test-" + UUID.randomUUID();
    private User user;
    private Report report;

    @Test
    @DisplayName("동시 승인 - 같은 제보를 10개 요청이 동시에 승인해도 1건만 성공하고 Marker는 1개만 생성")
    void approve_concurrentRequests_onlyOneSucceedsAndCreatesOneMarker() throws InterruptedException {
        // given - 승인 대기(PENDING) 제보 1건
        user = userRepository.save(User.builder()
                .email(tag + "@test.com").password("pw").nickname("tester").build());
        report = reportRepository.save(Report.builder()
                .user(user).latitude(48.8566).longitude(2.3522)
                .locationDescription(tag).storyContent("동시 승인 테스트").build());
        Long reportId = report.getId();
        long markersBefore = markerRepository.count();

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch start = new CountDownLatch(1); // 모든 스레드를 같은 순간에 출발시키는 신호
        CountDownLatch end = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger();
        // 실패 원인을 모아 "예상한 이유로 실패했는지"까지 검증 (커넥션 타임아웃 등 엉뚱한 실패를 걸러냄)
        List<Class<?>> failureTypes = Collections.synchronizedList(new ArrayList<>());

        // when - 10개 요청이 동시에 승인
        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    start.await();
                    reportService.approveReport(reportId);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureTypes.add(e.getClass());
                    System.out.println("승인 실패: " + e.getClass().getSimpleName());
                } finally {
                    end.countDown();
                }
            });
        }
        start.countDown();
        boolean finished = end.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        // then - 1건만 승인되고 나머지는 실패, 마커는 1개만 생성되어야 함
        long created = markerRepository.count() - markersBefore;
        System.out.println("성공 " + successCount.get() + "건, 실패 " + failureTypes.size() + "건, 생성된 마커 " + created + "개");

        assertThat(finished).isTrue();
        assertThat(successCount.get()).isEqualTo(1);
        // 동시에 읽은 요청은 낙관적 락 충돌, 첫 커밋 뒤에 읽은 요청은 PENDING 검사(IllegalArgumentException),
        // 둘 다 통과해 마커가 두 번 들어가면 markers.report_id UNIQUE 위반(DataIntegrityViolationException)으로 실패
        assertThat(failureTypes).hasSize(9)
                .isSubsetOf(ObjectOptimisticLockingFailureException.class, IllegalArgumentException.class,
                        DataIntegrityViolationException.class);
        assertThat(created).isEqualTo(1);
    }

    @AfterEach
    void cleanUp() {
        // FK 순서: markers(독립) → reports(user 참조) → users
        markerRepository.deleteAll(markerRepository.findAll().stream()
                .filter(m -> tag.equals(m.getLocationDescription())).toList());
        if (report != null) reportRepository.deleteById(report.getId());
        if (user != null) userRepository.deleteById(user.getId());
    }
}
