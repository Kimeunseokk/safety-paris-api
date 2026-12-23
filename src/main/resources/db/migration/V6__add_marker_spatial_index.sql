-- 반경 조회 1단계(사각형 필터)를 위도·경도 함께 좁히는 공간 인덱스(R-tree)로 바꿈 (측정: perf/results/*-load-spatial-index.md)
-- (latitude, longitude) 인덱스는 위도 띠만 좁혀, 밀집 지역에서 띠가 전체의 20~30%라 옵티마이저가 전체 스캔을 골랐음
-- location: 위도·경도에서 DB가 자동으로 채우는 생성 컬럼 → 엔티티·승인 코드 변경 없음, 두 값이 어긋날 수 없음
-- SRID 0: 컬럼 SRID를 고정해야 옵티마이저가 공간 인덱스를 씀. 4326 대신 0인 이유는 이 컬럼이 평면 사각형 비교에만 쓰이고
--         (실제 거리는 ST_Distance_Sphere), 4326은 사각형이 위도 90도를 넘으면 오류가 나기 때문
-- idx_markers_lat_lng: 이 인덱스를 쓰던 BETWEEN 조건이 없어져 삭제 (markers 위도·경도로 조회하는 다른 쿼리 없음)
ALTER TABLE markers
    ADD COLUMN location POINT GENERATED ALWAYS AS (POINT(longitude, latitude)) STORED NOT NULL SRID 0,
    ADD SPATIAL INDEX idx_markers_location (location),
    DROP INDEX idx_markers_lat_lng;
