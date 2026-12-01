package com.safetyparis.safetyparis_api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "markers")
@Getter
@NoArgsConstructor
public class Marker extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이 마커가 승인된 원본 제보 - markers.report_id의 UNIQUE 제약으로 제보 1건당 마커 1개를 DB가 보장
    // LAZY + getter 없음: 마커 조회 시 제보(작성자 정보 포함)를 읽지 않고, 응답 DTO에 실수로 넣을 수도 없게 함
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id", nullable = false, unique = true)
    @Getter(AccessLevel.NONE)
    private Report report;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    // 아래부터는 설계서 기준 인상착의 관련 필드 - 사용자가 기억 못 할 수 있어 전부 선택 입력(nullable)
    private String ageGroup;

    private String gender;

    private String clothing;

    private String race;

    private Integer headCount;

    private String height;

    private String build;

    private Boolean hasBeard;

    private Boolean hasGlasses;

    @Column(nullable = false)
    private String locationDescription;

    private String stolenItems;

    @Column(nullable = false)
    private String storyContent;

    @Builder
    public Marker(Report report, Double latitude, Double longitude, String ageGroup, String gender, String clothing, String race,
                  Integer headCount, String height, String build, Boolean hasBeard, Boolean hasGlasses,
                  String locationDescription, String stolenItems, String storyContent) {
        this.report = report;
        this.latitude = latitude;
        this.longitude = longitude;
        this.ageGroup = ageGroup;
        this.gender = gender;
        this.clothing = clothing;
        this.race = race;
        this.headCount = headCount;
        this.height = height;
        this.build = build;
        this.hasBeard = hasBeard;
        this.hasGlasses = hasGlasses;
        this.locationDescription = locationDescription;
        this.stolenItems = stolenItems;
        this.storyContent = storyContent;
    }

    // report값 marker로 전달하는 메소드
    public static Marker from(Report report) {
        return Marker.builder()
                .report(report)
                .latitude(report.getLatitude())
                .longitude(report.getLongitude())
                .ageGroup(report.getAgeGroup())
                .gender(report.getGender())
                .clothing(report.getClothing())
                .race(report.getRace())
                .headCount(report.getHeadCount())
                .height(report.getHeight())
                .build(report.getBuild())
                .hasBeard(report.getHasBeard())
                .hasGlasses(report.getHasGlasses())
                .locationDescription(report.getLocationDescription())
                .stolenItems(report.getStolenItems())
                .storyContent(report.getStoryContent())
                .build();
    }
}
