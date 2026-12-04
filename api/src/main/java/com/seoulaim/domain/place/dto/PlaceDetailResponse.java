package com.seoulaim.domain.place.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.entity.PlaceEvent;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * 장소 상세 (HT10)
 *
 * <ul>
 *   <li>opensAt·closesAt: 오늘(KST) 영업시간. 진행 중 이벤트에 운영시간이 있으면 이벤트 시간 우선, 휴무·영업시간 없음이면 null
 *   <li>openingHours: 요일별 영업시간 7개, 영업시간 없음이면 null
 *   <li>name·address: 한국어(없으면 영어) 기본 표시값. names·summaries·addresses 는 언어별 원본, 빈 언어는 null
 *   <li>artists[].artistId·artistNameEn·artistNames: 그룹 단위 연결이면 null
 *   <li>artists[].artistNames·artistGroupNames: 언어별 이름 (빈 언어는 null). *NameEn 은 하위 호환으로 유지
 *   <li>artists[].descriptions: 언어별 소개 문구. 그 언어 값이 없으면 description 으로 대체, 둘 다 없으면 null. description
 *       은 하위 호환으로 유지
 *   <li>keywordCodes: 장소 키워드 code, 키워드 노출 순서 (앱 지도 핀 종류 판단용)
 *   <li>periodStatus: 운영 기간 상태 (KST 오늘 기준). UPCOMING·ENDED 면 isOpenNow=false (opensAt·closesAt 은
 *       그대로)
 *   <li>operatingPeriods: 운영 기간 전체, 시작일순. 상시 장소는 빈 배열
 * </ul>
 */
public record PlaceDetailResponse(
    UUID id,
    String name,
    LocalizedText names,
    LocalizedText summaries,
    PlaceCategory category,
    String address,
    LocalizedText addresses,
    Location location,
    String phone,
    String homepageUrl,
    String naverMapUrl,
    @JsonFormat(pattern = "HH:mm") LocalTime opensAt,
    @JsonFormat(pattern = "HH:mm") LocalTime closesAt,
    boolean isOpenNow,
    List<PlaceOpeningHourResponse> openingHours,
    OngoingEvent ongoingEvent,
    List<String> imageKeys,
    List<ArtistLink> artists,
    boolean isFavorite,
    List<String> keywordCodes,
    PlacePeriodStatus periodStatus,
    List<OperatingPeriod> operatingPeriods) {

  public record Location(double latitude, double longitude) {}

  public record OngoingEvent(String title, LocalDate startsOn, LocalDate endsOn) {}

  // 운영 기간. 운영시간이 null 이면 장소의 상시 영업시간 사용
  public record OperatingPeriod(
      String title,
      LocalDate startsOn,
      LocalDate endsOn,
      @JsonFormat(pattern = "HH:mm") LocalTime opensAt,
      @JsonFormat(pattern = "HH:mm") LocalTime closesAt) {

    public static OperatingPeriod from(PlaceEvent event) {
      return new OperatingPeriod(
          event.getTitle(),
          event.getStartsOn(),
          event.getEndsOn(),
          event.getOpensAt(),
          event.getClosesAt());
    }
  }

  public record ArtistLink(
      UUID artistGroupId,
      String artistGroupNameEn,
      UUID artistId,
      String artistNameEn,
      String description,
      LocalizedText artistGroupNames,
      LocalizedText artistNames,
      LocalizedText descriptions) {

    public static ArtistLink from(ArtistPlace artistPlace) {
      boolean groupLink = artistPlace.getArtist() == null;
      return new ArtistLink(
          artistPlace.getArtistGroup().getId(),
          artistPlace.getArtistGroup().getNameEn(),
          groupLink ? null : artistPlace.getArtist().getId(),
          groupLink ? null : artistPlace.getArtist().getNameEn(),
          artistPlace.getDescription(),
          namesOf(artistPlace.getArtistGroup()),
          groupLink ? null : namesOf(artistPlace.getArtist()),
          artistPlace.getDescriptionsWithFallback());
    }
  }

  // 아티스트·그룹의 언어별 이름 (플랜 응답에서도 사용)
  public static LocalizedText namesOf(ArtistGroup group) {
    return new LocalizedText(
        group.getNameEn(), group.getNameKo(), group.getNameJa(), group.getNameZh());
  }

  public static LocalizedText namesOf(Artist artist) {
    return new LocalizedText(
        artist.getNameEn(), artist.getNameKo(), artist.getNameJa(), artist.getNameZh());
  }

  public static PlaceDetailResponse of(
      Place place,
      LocalTime opensAt,
      LocalTime closesAt,
      boolean isOpenNow,
      List<PlaceOpeningHourResponse> openingHours,
      PlaceEvent ongoingEvent,
      List<String> imageKeys,
      List<ArtistPlace> artistPlaces,
      boolean isFavorite,
      List<String> keywordCodes,
      PlacePeriodStatus periodStatus,
      List<PlaceEvent> events) {
    // Point 의 x = 경도, y = 위도
    Location location = new Location(place.getLocation().getY(), place.getLocation().getX());
    OngoingEvent event =
        ongoingEvent == null
            ? null
            : new OngoingEvent(
                ongoingEvent.getTitle(), ongoingEvent.getStartsOn(), ongoingEvent.getEndsOn());

    return new PlaceDetailResponse(
        place.getId(),
        place.getName(),
        place.getNames(),
        place.getSummaries(),
        place.getCategory(),
        place.getAddress(),
        place.getAddresses(),
        location,
        place.getPhone(),
        place.getHomepageUrl(),
        place.getNaverMapUrl(),
        opensAt,
        closesAt,
        isOpenNow,
        openingHours,
        event,
        imageKeys,
        artistPlaces.stream().map(ArtistLink::from).toList(),
        isFavorite,
        keywordCodes,
        periodStatus,
        events.stream().map(OperatingPeriod::from).toList());
  }
}
