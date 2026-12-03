package com.seoulaim.domain.place.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seoulaim.domain.place.dto.MapPlaceListRequest;
import com.seoulaim.domain.place.dto.MapPlaceResponse;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.Location;
import com.seoulaim.domain.place.dto.PlaceLinkType;
import com.seoulaim.domain.place.dto.PlacePeriodStatus;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.service.MapPlaceService;
import com.seoulaim.domain.place.service.PlaceFavoriteService;
import com.seoulaim.domain.place.service.PlaceService;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import com.seoulaim.global.security.SecurityTestConfig;
import com.seoulaim.global.security.TestAccessTokens;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PlaceController.class)
@Import(SecurityTestConfig.class)
class PlaceControllerTest {

  private static final String PATH = "/api/v1/places";

  @Autowired private MockMvc mockMvc;
  @Autowired private TestAccessTokens tokens;
  @MockitoBean private PlaceService placeService;
  @MockitoBean private PlaceFavoriteService placeFavoriteService;
  @MockitoBean private MapPlaceService mapPlaceService;

  @Test
  @DisplayName("artistId 로 조회하면 200 과 items·nextCursor(null) 를 반환한다")
  void getMapPlaces_artistId_200() throws Exception {
    UUID artistId = UUID.randomUUID();
    UUID placeId = UUID.randomUUID();
    MapPlaceResponse item =
        new MapPlaceResponse(
            placeId,
            "리즈 카페",
            new LocalizedText("Liz Cafe", "리즈 카페", null, null),
            new Location(37.5447, 127.0581),
            PlaceCategory.FANDOM_PLACE,
            List.of("CAFE"),
            "place/a.jpg",
            PlacePeriodStatus.UPCOMING,
            PlaceLinkType.GROUP);
    given(
            mapPlaceService.findMapPlaces(
                new MapPlaceListRequest(artistId, null, null, null, null, null)))
        .willReturn(new CursorPageResponse<>(List.of(item), null));

    mockMvc
        .perform(
            get(PATH)
                .param("artistId", artistId.toString())
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].id").value(placeId.toString()))
        .andExpect(jsonPath("$.items[0].location.latitude").value(37.5447))
        .andExpect(jsonPath("$.items[0].keywordCodes[0]").value("CAFE"))
        .andExpect(jsonPath("$.items[0].periodStatus").value("UPCOMING"))
        .andExpect(jsonPath("$.items[0].linkType").value("GROUP"))
        .andExpect(jsonPath("$.nextCursor").doesNotExist());
  }

  @Test
  @DisplayName("bounds 4개가 모두 오면 그대로 서비스에 넘긴다")
  void getMapPlaces_bounds전체_전달() throws Exception {
    UUID groupId = UUID.randomUUID();
    MapPlaceListRequest expected = new MapPlaceListRequest(null, groupId, 37.5, 126.9, 37.6, 127.1);
    given(mapPlaceService.findMapPlaces(expected))
        .willReturn(new CursorPageResponse<>(List.of(), null));

    mockMvc
        .perform(
            get(PATH)
                .param("artistGroupId", groupId.toString())
                .param("minLat", "37.5")
                .param("minLng", "126.9")
                .param("maxLat", "37.6")
                .param("maxLng", "127.1")
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID())))
        .andExpect(status().isOk());

    verify(mapPlaceService).findMapPlaces(eq(expected));
  }

  @Test
  @DisplayName("artistId·artistGroupId 가 모두 없으면 400 COMMON_INVALID_REQUEST")
  void getMapPlaces_대상없음_400() throws Exception {
    mockMvc
        .perform(get(PATH).header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"))
        .andExpect(jsonPath("$.fields.targetGiven").exists());

    verify(mapPlaceService, never()).findMapPlaces(any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"minLat", "minLng", "maxLat", "maxLng"})
  @DisplayName("bounds 중 하나라도 빠지면 400 COMMON_INVALID_REQUEST")
  void getMapPlaces_bounds일부_400(String missing) throws Exception {
    var request =
        get(PATH)
            .param("artistId", UUID.randomUUID().toString())
            .header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID()));
    for (String[] pair :
        new String[][] {
          {"minLat", "37.5"}, {"minLng", "126.9"}, {"maxLat", "37.6"}, {"maxLng", "127.1"}
        }) {
      if (!pair[0].equals(missing)) {
        request.param(pair[0], pair[1]);
      }
    }

    mockMvc
        .perform(request)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"))
        .andExpect(jsonPath("$.fields.boundsComplete").exists());

    verify(mapPlaceService, never()).findMapPlaces(any());
  }

  @Test
  @DisplayName("min 이 max 보다 크거나 위도 범위를 넘으면 400")
  void getMapPlaces_bounds값오류_400() throws Exception {
    String artistId = UUID.randomUUID().toString();
    String bearer = tokens.bearer(UUID.randomUUID());

    mockMvc
        .perform(
            get(PATH)
                .param("artistId", artistId)
                .param("minLat", "37.6")
                .param("minLng", "126.9")
                .param("maxLat", "37.5")
                .param("maxLng", "127.1")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.boundsOrdered").exists());
    mockMvc
        .perform(
            get(PATH)
                .param("artistId", artistId)
                .param("minLat", "-91")
                .param("minLng", "126.9")
                .param("maxLat", "37.5")
                .param("maxLng", "127.1")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.minLat").exists());
  }

  @Test
  @DisplayName("없는 멤버면 404 ARTIST_NOT_FOUND")
  void getMapPlaces_없는멤버_404() throws Exception {
    UUID artistId = UUID.randomUUID();
    given(mapPlaceService.findMapPlaces(any()))
        .willThrow(new BusinessException(ErrorCode.ARTIST_NOT_FOUND));

    mockMvc
        .perform(
            get(PATH)
                .param("artistId", artistId.toString())
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(UUID.randomUUID())))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ARTIST_NOT_FOUND"));
  }

  @Test
  @DisplayName("access token 없이 조회하면 401")
  void getMapPlaces_토큰없음_401() throws Exception {
    mockMvc
        .perform(get(PATH).param("artistId", UUID.randomUUID().toString()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));

    verify(mapPlaceService, never()).findMapPlaces(any());
  }

  @Test
  @DisplayName("GET /places/{placeId} 는 목록이 아니라 기존 상세 조회로 간다 (경로 충돌 없음)")
  void getPlace_상세경로_충돌없음() throws Exception {
    UUID userId = UUID.randomUUID();
    UUID placeId = UUID.randomUUID();
    given(placeService.getPlaceDetail(userId, placeId))
        .willThrow(new BusinessException(ErrorCode.PLACE_NOT_FOUND));

    mockMvc
        .perform(get(PATH + "/" + placeId).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));

    verify(placeService).getPlaceDetail(userId, placeId);
    verify(mapPlaceService, never()).findMapPlaces(any());
  }
}
