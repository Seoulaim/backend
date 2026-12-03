package com.seoulaim.domain.place.dto;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 지도 장소 목록 조건
 *
 * <ul>
 *   <li>artistId·artistGroupId 중 하나 이상 필수. 둘 다 오면 artistId 기준으로 조회하고, 멤버가 그 그룹 소속이 아니면
 *       ARTIST_NOT_IN_GROUP
 *   <li>bounds(minLat·minLng·maxLat·maxLng)는 선택. 4개가 모두 와야 적용, 일부만 오면 400
 * </ul>
 */
public record MapPlaceListRequest(
    UUID artistId,
    UUID artistGroupId,
    @DecimalMin("-90") @DecimalMax("90") Double minLat,
    @DecimalMin("-180") @DecimalMax("180") Double minLng,
    @DecimalMin("-90") @DecimalMax("90") Double maxLat,
    @DecimalMin("-180") @DecimalMax("180") Double maxLng) {

  // 사각형 범위. 위도·경도 모두 min ≤ max
  public record Bounds(double minLat, double minLng, double maxLat, double maxLng) {}

  @Hidden
  @AssertTrue(message = "artistId 또는 artistGroupId 가 필요합니다")
  public boolean isTargetGiven() {
    return artistId != null || artistGroupId != null;
  }

  @Hidden
  @AssertTrue(message = "minLat·minLng·maxLat·maxLng 는 모두 함께 보내야 합니다")
  public boolean isBoundsComplete() {
    long given = Stream.of(minLat, minLng, maxLat, maxLng).filter(v -> v != null).count();
    return given == 0 || given == 4;
  }

  @Hidden
  @AssertTrue(message = "min 값은 max 값보다 클 수 없습니다")
  public boolean isBoundsOrdered() {
    return !hasBounds() || (minLat <= maxLat && minLng <= maxLng);
  }

  public boolean hasBounds() {
    return minLat != null && minLng != null && maxLat != null && maxLng != null;
  }

  // bounds 가 없으면 null
  public Bounds bounds() {
    return hasBounds() ? new Bounds(minLat, minLng, maxLat, maxLng) : null;
  }
}
