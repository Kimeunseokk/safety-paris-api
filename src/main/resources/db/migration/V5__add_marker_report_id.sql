-- 제보 1건당 마커 1개를 코드(PENDING 검사·@Version)뿐 아니라 DB 제약으로도 보장
-- report_id: 마커가 어느 제보에서 승인됐는지 연결 (NOT NULL - 제보 없는 마커 금지)
-- uk_markers_report_id: 같은 제보로 마커가 두 번 생기면 INSERT 자체가 실패
-- fk_markers_report: 없는 제보를 가리키는 마커 금지
-- 주의: markers에 기존 행이 있으면 NOT NULL·FK 때문에 실패함 (개발 DB 0건 확인, 운영 데이터는 보존 불필요로 결정)
ALTER TABLE markers
    ADD COLUMN report_id BIGINT NOT NULL,
    ADD CONSTRAINT uk_markers_report_id UNIQUE (report_id),
    ADD CONSTRAINT fk_markers_report FOREIGN KEY (report_id) REFERENCES reports (id);
