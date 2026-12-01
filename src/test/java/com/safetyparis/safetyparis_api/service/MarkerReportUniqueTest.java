package com.safetyparis.safetyparis_api.service;

import com.safetyparis.safetyparis_api.entity.Marker;
import com.safetyparis.safetyparis_api.entity.Report;
import com.safetyparis.safetyparis_api.entity.User;
import com.safetyparis.safetyparis_api.repository.MarkerRepository;
import com.safetyparis.safetyparis_api.repository.ReportRepository;
import com.safetyparis.safetyparis_api.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// "제보 1건당 마커 1개"를 코드(PENDING 검사·@Version)가 아니라 DB 제약으로도 보장하는지 확인.
// 승인 로직을 거치지 않는 경로(재승인 기능, 관리자 도구, 일괄 등록 등)를 가정해 저장소로 직접 두 번 저장한다.
// @Transactional: 테스트가 끝나면 넣은 데이터를 롤백
@SpringBootTest
@Transactional
class MarkerReportUniqueTest {

    @Autowired MarkerRepository markerRepository;
    @Autowired ReportRepository reportRepository;
    @Autowired UserRepository userRepository;

    @Test
    @DisplayName("같은 제보로 마커를 두 번 저장하면 두 번째는 DB의 UNIQUE 제약(uk_markers_report_id)이 거부")
    void sameReportTwice_secondMarkerRejectedByUniqueConstraint() {
        String tag = "unique-test-" + UUID.randomUUID();
        User user = userRepository.save(User.builder().email(tag + "@test.com").password("pw").nickname("tester").build());
        Report report = reportRepository.save(Report.builder().user(user).latitude(48.8566).longitude(2.3522)
                .locationDescription(tag).storyContent("UNIQUE 제약 테스트").build());

        markerRepository.saveAndFlush(Marker.from(report));

        assertThatThrownBy(() -> markerRepository.saveAndFlush(Marker.from(report)))
                .isInstanceOf(DataIntegrityViolationException.class)
                // GlobalExceptionHandler가 409로 가르는 기준(가장 안쪽 원인 메시지의 제약 이름)이 실제 MySQL 예외에도 들어 있는지
                .satisfies(e -> assertThat(((DataIntegrityViolationException) e).getMostSpecificCause().getMessage())
                        .contains("uk_markers_report_id"));
    }
}
