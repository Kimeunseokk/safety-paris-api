package com.safetyparis.safetyparis_api.service;

import com.safetyparis.safetyparis_api.dto.MarkerListResponseDto;
import com.safetyparis.safetyparis_api.dto.MarkerRadiusResponseDto;
import com.safetyparis.safetyparis_api.entity.Marker;
import com.safetyparis.safetyparis_api.entity.Report;
import com.safetyparis.safetyparis_api.entity.User;
import com.safetyparis.safetyparis_api.repository.MarkerRepository;
import com.safetyparis.safetyparis_api.repository.ReportRepository;
import com.safetyparis.safetyparis_api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// 반경 조회 통합 테스트 - 실제 MySQL의 BETWEEN + ST_Distance_Sphere로 확인 (Mock으로는 SQL을 검증할 수 없음)
// @Transactional: 테스트가 끝나면 넣은 마커를 롤백해 DB에 남기지 않음
@SpringBootTest
@Transactional
class MarkerRadiusQueryTest {

    // 기준점: 파리 시청
    private static final double LAT = 48.8566;
    private static final double LNG = 2.3522;
    // 서비스 상수를 쓰지 않고 독립적으로 계산 (서비스 상수가 바뀌면 테스트가 잡도록)
    private static final double M_PER_DEG = 6_370_986 * Math.PI / 180;

    @Autowired MarkerService markerService;
    @Autowired MarkerRepository markerRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired ReportRepository reportRepository;
    @Autowired UserRepository userRepository;

    private User user;

    @BeforeEach
    void setUp() {
        user = userRepository.save(User.builder()
                .email("radius-test-" + UUID.randomUUID() + "@test.com").password("pw").nickname("tester").build());
    }

    private Long north(double meters) {
        return save(LAT + meters / M_PER_DEG, LNG);
    }

    private Long east(double meters) {
        return save(LAT, LNG + meters / (M_PER_DEG * Math.cos(Math.toRadians(LAT))));
    }

    // 마커는 제보 1건당 1개(report_id NOT NULL·UNIQUE)라 마커마다 같은 좌표의 제보를 먼저 만들고 승인 경로(Marker.from)로 생성
    private Long save(double lat, double lng) {
        Report report = reportRepository.save(Report.builder().user(user).latitude(lat).longitude(lng)
                .locationDescription("반경 테스트").storyContent("반경 테스트").build());
        return markerRepository.saveAndFlush(Marker.from(report)).getId();
    }

    private List<Long> findIds(int radius) {
        return markerService.getMarkersWithinRadius(LAT, LNG, radius).markers().stream()
                .map(MarkerListResponseDto::getId).toList();
    }

    @Test
    @DisplayName("3km 조회 - 1km, 2.9km 마커만 나오고 3.1km, 10km 마커는 제외")
    void withinRadius_includesOnlyInside() {
        Long m1km = north(1_000), m2_9km = north(2_900), m3_1km = north(3_100), m10km = north(10_000);

        assertThat(findIds(3_000)).contains(m1km, m2_9km).doesNotContain(m3_1km, m10km);
    }

    @Test
    @DisplayName("3km 조회 - 사각형 대각선 모서리(원 밖, 사각형 안) 마커는 2단계 거리 계산에서 제외")
    void withinRadius_excludesBoxCorner() {
        // 북동쪽으로 각 2.5km → 실제 거리 약 3.54km: BETWEEN 사각형은 통과하지만 원 밖
        Long corner = save(LAT + 2_500 / M_PER_DEG, LNG + 2_500 / (M_PER_DEG * Math.cos(Math.toRadians(LAT))));

        assertThat(findIds(3_000)).doesNotContain(corner);
    }

    @Test
    @DisplayName("3km 조회 - 정북·정동 2,998m 경계 마커도 포함 (사각형과 거리 계산의 지구 반지름 기준 일치 검증)")
    void withinRadius_includesNearBoundary() {
        // 111320m/도로 사각형을 만들면 반변이 약 2,996.6m라 아래 두 마커가 1단계에서 빠짐 - 이 버그를 잡는 테스트
        // 정동은 경도 방향 cos(위도) 계산까지 검증
        Long north = north(2_998), east = east(2_998);

        // 전제 확인: 두 마커가 MySQL 기준으로 실제 3km 원 안에 있음
        for (Long id : List.of(north, east)) {
            Double distance = jdbcTemplate.queryForObject(
                    "SELECT ST_Distance_Sphere(POINT(longitude, latitude), POINT(?, ?)) FROM markers WHERE id = ?",
                    Double.class, LNG, LAT, id);
            assertThat(distance).isBetween(2_990.0, 3_000.0);
        }

        assertThat(findIds(3_000)).contains(north, east);
    }

    @Test
    @DisplayName("사각형 필터 - 사각형 경계선 위의 마커도 후보에 포함 (MBRIntersects는 BETWEEN처럼 경계 포함, MBRContains면 빠짐)")
    void boxFilter_includesMarkerOnBoxEdge() {
        // 1km 북쪽 마커의 위도를 사각형 북쪽 변으로 지정 → 마커가 정확히 경계선 위. 원(3km) 안이라 거리 조건은 통과
        double markerLat = LAT + 1_000 / M_PER_DEG;
        Long onEdge = save(markerLat, LNG);

        List<Long> ids = markerRepository.findWithinRadius(LAT, LNG, 3_000,
                        LAT - 0.01, markerLat, LNG - 0.01, LNG + 0.01, 10).stream()
                .map(Marker::getId).toList();

        assertThat(ids).contains(onEdge);
    }

    @Test
    @DisplayName("위도 90도(북극) 조회 - 사각형이 위도 90도를 넘고 경도 폭이 매우 커져도 오류 없이 응답")
    void northPole_respondsWithoutError() {
        // 극점에서 1.1km 떨어진 마커 (위도 89.99도)
        Long nearPole = save(89.99, 0.0);

        MarkerRadiusResponseDto res = markerService.getMarkersWithinRadius(90.0, 0.0, 3_000);

        assertThat(res.markers()).extracting(MarkerListResponseDto::getId).contains(nearPole);
        assertThat(res.truncated()).isFalse();
    }

    // 아래 두 테스트는 다른 데이터가 섞이지 않도록 남태평양 한가운데(마커가 있을 수 없는 곳)를 기준점으로 씀
    private static final double SEA_LAT = -45.0;
    private static final double SEA_LNG = -150.0;

    // 기준점에서 i×5m(i = 1…n) 떨어진 마커 n개를 만들고, 가까운 순 id 목록을 돌려줌
    // ORDER BY 없이도 우연히 가까운 순으로 읽히지 않게 두 가지를 섞음:
    //  - 먼 것부터 저장 → PK 순으로 읽으면 먼 마커가 앞에 옴
    //  - 홀수 번째는 남쪽, 짝수 번째는 북쪽 → (latitude, longitude) 인덱스 순으로 읽으면 가장 먼 남쪽 마커가 앞에 옴
    private List<Long> saveAroundSea(int n) {
        Long[] byDistance = new Long[n];
        for (int i = n; i >= 1; i--) {
            int direction = (i % 2 == 1) ? -1 : 1;
            byDistance[i - 1] = save(SEA_LAT + direction * i * 5 / M_PER_DEG, SEA_LNG);
        }
        return List.of(byDistance);
    }

    @Test
    @DisplayName("상한 - 반경 안 마커가 상한(500) 이하면 전부 돌려주고 truncated=false")
    void underCap_returnsAll_notTruncated() {
        List<Long> saved = saveAroundSea(3);

        MarkerRadiusResponseDto res = markerService.getMarkersWithinRadius(SEA_LAT, SEA_LNG, 3_000);

        assertThat(res.markers()).extracting(MarkerListResponseDto::getId).containsExactlyElementsOf(saved);
        assertThat(res.truncated()).isFalse();
    }

    @Test
    @DisplayName("상한 - 상한보다 1건 많으면 가까운 순으로 상한만큼만 돌려주고 truncated=true (가장 먼 마커가 빠짐)")
    void overCapByOne_returnsNearest_truncated() {
        List<Long> saved = saveAroundSea(MarkerService.MAX_RESULTS + 1); // 5m ~ 2,505m, 모두 3km 안. 가장 먼 501번째는 남쪽 끝

        MarkerRadiusResponseDto res = markerService.getMarkersWithinRadius(SEA_LAT, SEA_LNG, 3_000);

        assertThat(res.truncated()).isTrue();
        assertThat(res.markers()).extracting(MarkerListResponseDto::getId)
                .containsExactlyElementsOf(saved.subList(0, MarkerService.MAX_RESULTS)) // 가까운 순 그대로
                .doesNotContain(saved.get(MarkerService.MAX_RESULTS));                 // 가장 먼 2,505m 마커 제외
    }
}
