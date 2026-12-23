package com.safetyparis.safetyparis_api.repository;

import com.safetyparis.safetyparis_api.entity.Marker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MarkerRepository extends JpaRepository<Marker, Long> {

    // 1단계: 원을 감싸는 사각형으로 필터 → 공간 인덱스 idx_markers_location(location = POINT(경도, 위도))으로 후보만 남김
    //        MBRIntersects는 BETWEEN처럼 경계선 위의 점을 포함함 (MBRContains는 경계를 빼고, MBRCovers는 인덱스를 못 탐)
    // 2단계: 남은 후보만 ST_Distance_Sphere로 실제 거리 계산해 원 밖(사각형 모서리) 제거
    // POINT 인자 순서는 (경도, 위도) - ST_Distance_Sphere가 x=경도, y=위도로 해석함
    // 가까운 순으로 limit건만 DB에서 잘라 옴 - 앱에서 전부 읽고 자르면 밀집 지역에서 힙이 터짐(perf/results/2026-12-20-load-baseline.md)
    @Query(value = """
            SELECT * FROM markers
            WHERE MBRIntersects(LineString(POINT(:minLng, :minLat), POINT(:maxLng, :maxLat)), location)
              AND ST_Distance_Sphere(POINT(longitude, latitude), POINT(:lng, :lat)) <= :radius
            ORDER BY ST_Distance_Sphere(POINT(longitude, latitude), POINT(:lng, :lat))
            LIMIT :limit
            """, nativeQuery = true)
    List<Marker> findWithinRadius(double lat, double lng, int radius,
                                  double minLat, double maxLat, double minLng, double maxLng, int limit);
}
