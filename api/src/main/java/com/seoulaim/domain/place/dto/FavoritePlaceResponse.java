package com.seoulaim.domain.place.dto;

import com.seoulaim.domain.place.dto.PlaceDetailResponse.Location;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceFavorite;
import java.time.Instant;
import java.util.UUID;

/**
 * 즐겨찾기 장소 목록 항목 (MA03)
 *
 * <ul>
 *   <li>id: 장소 id (즐겨찾기 해제 PUT·DELETE /places/{id}/favorite 에 그대로 사용)
 *   <li>name·address: 한국어(없으면 영어) 기본 표시값. names·addresses 는 언어별 원본, 빈 언어는 null
 *   <li>thumbnailImageKey: 대표 이미지(display_order 최소) S3 key, 없으면 null
 *   <li>favoritedAt: 즐겨찾기 등록 시각
 * </ul>
 */
public record FavoritePlaceResponse(
    UUID id,
    String name,
    LocalizedText names,
    String address,
    LocalizedText addresses,
    String thumbnailImageKey,
    Location location,
    Instant favoritedAt) {

  public static FavoritePlaceResponse of(PlaceFavorite favorite, String thumbnailImageKey) {
    Place place = favorite.getPlace();
    // Point 의 x = 경도, y = 위도
    return new FavoritePlaceResponse(
        place.getId(),
        place.getName(),
        place.getNames(),
        place.getAddress(),
        place.getAddresses(),
        thumbnailImageKey,
        new Location(place.getLocation().getY(), place.getLocation().getX()),
        favorite.getCreatedAt());
  }
}
