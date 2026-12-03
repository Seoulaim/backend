package com.seoulaim.domain.place.dto;

import com.seoulaim.domain.place.dto.PlaceDetailResponse.Location;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceCategory;
import java.util.List;
import java.util.UUID;

/**
 * 지도 장소 목록 항목 (HM 지도 핀)
 *
 * <ul>
 *   <li>name: 한국어(없으면 영어) 기본 표시값, names: 언어별 원본 (빈 언어는 null)
 *   <li>keywordCodes: 키워드 노출 순서 (앱이 핀 종류 판단)
 *   <li>thumbnailImageKey: 대표 이미지 S3 key, 없으면 null
 *   <li>periodStatus: ALWAYS·ONGOING·UPCOMING (ENDED 는 목록에서 제외)
 * </ul>
 */
public record MapPlaceResponse(
    UUID id,
    String name,
    LocalizedText names,
    Location location,
    PlaceCategory category,
    List<String> keywordCodes,
    String thumbnailImageKey,
    PlacePeriodStatus periodStatus,
    PlaceLinkType linkType) {

  public static MapPlaceResponse of(
      Place place,
      List<String> keywordCodes,
      String thumbnailImageKey,
      PlacePeriodStatus periodStatus,
      PlaceLinkType linkType) {
    // Point 의 x = 경도, y = 위도
    return new MapPlaceResponse(
        place.getId(),
        place.getName(),
        place.getNames(),
        new Location(place.getLocation().getY(), place.getLocation().getX()),
        place.getCategory(),
        keywordCodes,
        thumbnailImageKey,
        periodStatus,
        linkType);
  }
}
