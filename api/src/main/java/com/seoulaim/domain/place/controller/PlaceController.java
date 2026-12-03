package com.seoulaim.domain.place.controller;

import com.seoulaim.domain.place.dto.MapPlaceListRequest;
import com.seoulaim.domain.place.dto.MapPlaceResponse;
import com.seoulaim.domain.place.dto.PlaceDetailResponse;
import com.seoulaim.domain.place.service.MapPlaceService;
import com.seoulaim.domain.place.service.PlaceFavoriteService;
import com.seoulaim.domain.place.service.PlaceService;
import com.seoulaim.global.common.CurrentUserId;
import com.seoulaim.global.common.CursorPageResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/places")
@RequiredArgsConstructor
public class PlaceController {

  private final PlaceService placeService;
  private final PlaceFavoriteService placeFavoriteService;
  private final MapPlaceService mapPlaceService;

  // GET /places 와 GET /places/{placeId} 는 경로 변수 유무로 구분 → 충돌 없음
  @Operation(
      summary = "지도 장소 목록 (멤버·그룹별, 범위 선택, 기간 끝난 장소 제외, 최대 500건)",
      description =
          "artistId 또는 artistGroupId 필수. 멤버 조회는 그룹 단위 장소도 포함(linkType)."
              + " minLat·minLng·maxLat·maxLng 는 4개 모두 보낼 때만 적용")
  @GetMapping
  public CursorPageResponse<MapPlaceResponse> getMapPlaces(
      @ParameterObject @Valid @ModelAttribute MapPlaceListRequest request) {
    return mapPlaceService.findMapPlaces(request);
  }

  @Operation(summary = "장소 상세 조회")
  @GetMapping("/{placeId}")
  public PlaceDetailResponse getPlace(@CurrentUserId UUID userId, @PathVariable UUID placeId) {
    return placeService.getPlaceDetail(userId, placeId);
  }

  @Operation(summary = "장소 즐겨찾기 등록 (반복 호출 시 결과 동일)")
  @PutMapping("/{placeId}/favorite")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void addFavorite(@CurrentUserId UUID userId, @PathVariable UUID placeId) {
    placeFavoriteService.addFavorite(userId, placeId);
  }

  @Operation(summary = "장소 즐겨찾기 해제 (반복 호출 시 결과 동일)")
  @DeleteMapping("/{placeId}/favorite")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void removeFavorite(@CurrentUserId UUID userId, @PathVariable UUID placeId) {
    placeFavoriteService.removeFavorite(userId, placeId);
  }
}
