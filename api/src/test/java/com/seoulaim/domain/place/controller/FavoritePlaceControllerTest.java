package com.seoulaim.domain.place.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seoulaim.domain.place.dto.FavoritePlaceResponse;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.Location;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.service.PlaceFavoriteService;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import com.seoulaim.global.security.SecurityTestConfig;
import com.seoulaim.global.security.TestAccessTokens;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FavoritePlaceController.class)
@Import(SecurityTestConfig.class)
class FavoritePlaceControllerTest {

  private static final String PATH = "/api/v1/users/me/favorite-places";

  @Autowired private MockMvc mockMvc;
  @Autowired private TestAccessTokens tokens;
  @MockitoBean private PlaceFavoriteService placeFavoriteService;

  @Test
  @DisplayName("size 없이 조회하면 기본 50 으로 조회하고 items·nextCursor 를 반환한다")
  void getFavoritePlaces_기본size50() throws Exception {
    UUID userId = UUID.randomUUID();
    UUID placeId = UUID.randomUUID();
    FavoritePlaceResponse item =
        new FavoritePlaceResponse(
            placeId,
            "어니언 성수",
            new LocalizedText("Onion", "어니언 성수", null, null),
            "서울 성동구 아차산로9길 8",
            new LocalizedText(null, "서울 성동구 아차산로9길 8", null, null),
            "place/a.jpg",
            new Location(37.5447, 127.0581),
            Instant.parse("2026-10-01T00:00:00Z"));
    given(placeFavoriteService.findFavoritePlaces(userId, null, 50))
        .willReturn(new CursorPageResponse<>(List.of(item), "next"));

    mockMvc
        .perform(get(PATH).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].id").value(placeId.toString()))
        .andExpect(jsonPath("$.items[0].names.en").value("Onion"))
        .andExpect(jsonPath("$.items[0].thumbnailImageKey").value("place/a.jpg"))
        .andExpect(jsonPath("$.items[0].location.latitude").value(37.5447))
        .andExpect(jsonPath("$.items[0].favoritedAt").value("2026-10-01T00:00:00Z"))
        .andExpect(jsonPath("$.nextCursor").value("next"));
  }

  @Test
  @DisplayName("size 100 은 허용하고 cursor 를 그대로 넘긴다")
  void getFavoritePlaces_size100_허용() throws Exception {
    UUID userId = UUID.randomUUID();
    given(placeFavoriteService.findFavoritePlaces(userId, "abc", 100))
        .willReturn(new CursorPageResponse<>(List.of(), null));

    mockMvc
        .perform(
            get(PATH)
                .param("cursor", "abc")
                .param("size", "100")
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items").isEmpty());
  }

  @Test
  @DisplayName("size 가 100 을 넘으면 400 COMMON_INVALID_REQUEST 를 반환한다")
  void getFavoritePlaces_size상한초과_400() throws Exception {
    mockMvc
        .perform(
            get(PATH)
                .param("size", "101")
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"));

    verify(placeFavoriteService, never()).findFavoritePlaces(any(), any(), anyInt());
  }

  @Test
  @DisplayName("잘못된 cursor 면 400 PLACE_INVALID_CURSOR 를 반환한다")
  void getFavoritePlaces_잘못된커서_400() throws Exception {
    UUID userId = UUID.randomUUID();
    given(placeFavoriteService.findFavoritePlaces(eq(userId), eq("bad"), anyInt()))
        .willThrow(new BusinessException(ErrorCode.PLACE_INVALID_CURSOR));

    mockMvc
        .perform(
            get(PATH)
                .param("cursor", "bad")
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PLACE_INVALID_CURSOR"));
  }

  @Test
  @DisplayName("access token 없이 조회하면 401 을 반환한다")
  void getFavoritePlaces_토큰없음_401() throws Exception {
    mockMvc
        .perform(get(PATH))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));

    verify(placeFavoriteService, never()).findFavoritePlaces(any(), isNull(), anyInt());
  }
}
