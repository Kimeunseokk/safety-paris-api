package com.safetyparis.safetyparis_api.service;

import com.safetyparis.safetyparis_api.dto.AdminResponseDto;
import com.safetyparis.safetyparis_api.dto.ReportCreateRequestDto;
import com.safetyparis.safetyparis_api.dto.ReportResponseDto;
import com.safetyparis.safetyparis_api.entity.Marker;
import com.safetyparis.safetyparis_api.entity.Report;
import com.safetyparis.safetyparis_api.entity.ReportStatus;
import com.safetyparis.safetyparis_api.entity.User;
import com.safetyparis.safetyparis_api.repository.MarkerRepository;
import com.safetyparis.safetyparis_api.repository.ReportRepository;
import com.safetyparis.safetyparis_api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReportService {
    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final MarkerRepository markerRepository;

    @Transactional
    public ReportResponseDto createReport(String email,ReportCreateRequestDto reportCreateRequestDto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NoSuchElementException("존재하지 않는 사용자입니다"));
        Report report = reportRepository.save(reportCreateRequestDto.toEntity(user));
        return new ReportResponseDto(report);
    }

    // 처리 진행중 목록 조회
    public List<AdminResponseDto> getPendingList() {
        return reportRepository.findByStatus(ReportStatus.PENDING)
                .stream()
                .map(AdminResponseDto::new)
                .toList();
    }

    // 승인하기 - 상태 변경 후 Report 값을 복사한 Marker 저장(지도 노출)
    // 순서대로 들어온 중복 승인은 approve()의 PENDING 검사가 막고(400),
    // 동시에 들어와 둘 다 PENDING을 읽은 경우는 Report의 @Version이 충돌로 막음(409),
    // 그래도 마커가 두 번 들어가면 markers.report_id UNIQUE 제약이 마지막으로 막음
    @Transactional
    public AdminResponseDto approveReport(Long reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new NoSuchElementException("존재하지 않는 제보입니다. id=" + reportId));
        report.approve();
        // 버전 검사 UPDATE를 마커 INSERT보다 먼저 실행 - 마커 id가 IDENTITY라 save() 즉시 INSERT되는데,
        // UPDATE가 커밋 때까지 밀리면 늦은 요청의 INSERT(FK 검사로 reports 행 S 락)와 먼저 온 요청의 UPDATE(X 락)가
        // 서로 기다려 데드락(500)이 됨. 먼저 UPDATE하면 늦은 요청은 INSERT 전에 낙관적 락 충돌(409)로 끝남
        reportRepository.flush();
        markerRepository.save(Marker.from(report));
        return new AdminResponseDto(report);
    }

    // 승인 거절하기 - 상태만 변경 (Marker 생성 없음)
    @Transactional
    public AdminResponseDto rejectReport(Long reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new NoSuchElementException("존재하지 않는 제보입니다. id=" + reportId));
        report.reject();
        return new AdminResponseDto(report);
    }
}
