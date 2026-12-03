package com.seoulaim.domain.place.controller;

import com.seoulaim.domain.place.dto.FavoritePlaceListRequest;
import com.seoulaim.domain.place.dto.FavoritePlaceResponse;
import com.seoulaim.domain.place.service.PlaceFavoriteService;
import com.seoulaim.global.common.CurrentUserId;
import com.seoulaim.global.common.CursorPageResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me/favorite-places")
@RequiredArgsConstructor
public class FavoritePlaceController {

  private final PlaceFavoriteService placeFavoriteService;

  @Operation(summary = "내 즐겨찾기 장소 목록 (최근 등록순, 숨김 장소 제외, size 기본 50·최대 100)")
  @GetMapping
  public CursorPageResponse<FavoritePlaceResponse> getFavoritePlaces(
      @CurrentUserId UUID userId,
      @ParameterObject @Valid @ModelAttribute FavoritePlaceListRequest request) {
    return placeFavoriteService.findFavoritePlaces(
        userId, request.cursor(), request.sizeOrDefault());
  }
}
