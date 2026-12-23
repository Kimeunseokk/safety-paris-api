package com.safetyparis.safetyparis_api.dto;

import java.util.List;

// 반경 조회 응답 - truncated가 true면 반경 안 마커가 상한보다 많아 가까운 순으로 잘린 것 (클라이언트는 "지도를 확대하세요" 안내에 사용)
public record MarkerRadiusResponseDto(List<MarkerListResponseDto> markers, boolean truncated) {
}
