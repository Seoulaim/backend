package com.seoulaim.domain.place.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seoulaim.domain.place.admin.dto.AdminPlaceArtistResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceDetailResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceRequest;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.Location;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.service.AdminPlaceService;
import com.seoulaim.global.security.SecurityTestConfig;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminPlaceController.class)
@Import(SecurityTestConfig.class)
@TestPropertySource(properties = "app.admin.key=test-admin-key")
class AdminPlaceControllerTest {

  private static final String ADMIN_KEY = "test-admin-key";
  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID ARTIST_ID = UUID.randomUUID();

  @Autowired private MockMvc mockMvc;
  @MockitoBean private AdminPlaceService adminPlaceService;

  private static String body(String artistJson) {
    return """
        {
          "name": { "en": "SAN cafe" },
          "summary": { "en": "summary" },
          "address": { "ko": "서울 마포구 와우산로 21", "en": "21 Wausan-ro" },
          "location": { "latitude": 37.55, "longitude": 126.92 },
          "artists": [ %s ]
        }
        """
        .formatted(artistJson);
  }

  private static AdminPlaceDetailResponse detail(UUID id, AdminPlaceArtistResponse artist) {
    return new AdminPlaceDetailResponse(
        id,
        new LocalizedText("SAN cafe", null, null, null),
        new LocalizedText("summary", null, null, null),
        PlaceCategory.FANDOM_PLACE,
        true,
        new LocalizedText("21 Wausan-ro", "서울 마포구 와우산로 21", null, null),
        null,
        new Location(37.55, 126.92),
        60,
        null,
        null,
        null,
        List.of(),
        List.of(),
        null,
        null,
        List.of(),
        List.of(artist),
        Instant.parse("2026-12-04T00:00:00Z"));
  }

  @Test
  @DisplayName("기존 어드민 웹처럼 description 만 보내면 그대로 통과하고 descriptions 는 null 로 넘어간다")
  void createPlace_description만_통과() throws Exception {
    UUID placeId = UUID.randomUUID();
    given(adminPlaceService.createPlace(any()))
        .willReturn(
            detail(
                placeId,
                new AdminPlaceArtistResponse(
                    GROUP_ID,
                    "ATEEZ",
                    ARTIST_ID,
                    "SAN",
                    "산 생일",
                    new LocalizedText("ATEEZ", null, null, null),
                    new LocalizedText("SAN", null, null, null),
                    new LocalizedText(null, null, null, null))));

    mockMvc
        .perform(
            post("/api/v1/admin/places")
                .header("X-Admin-Key", ADMIN_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    body(
                        """
                        { "artistGroupId": "%s", "artistId": "%s", "description": "산 생일" }
                        """
                            .formatted(GROUP_ID, ARTIST_ID))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.artists[0].description").value("산 생일"))
        .andExpect(jsonPath("$.artists[0].descriptions.en").value(nullValue()));

    ArgumentCaptor<AdminPlaceRequest> captor = ArgumentCaptor.forClass(AdminPlaceRequest.class);
    verify(adminPlaceService).createPlace(captor.capture());
    AdminPlaceRequest.AdminPlaceArtistRequest artist = captor.getValue().artists().getFirst();
    assertThat(artist.description()).isEqualTo("산 생일");
    assertThat(artist.descriptions()).isNull();
  }

  @Test
  @DisplayName("descriptions 를 보내면 언어별 값이 서비스로 넘어간다")
  void updatePlace_descriptions_전달() throws Exception {
    UUID placeId = UUID.randomUUID();
    given(adminPlaceService.updatePlace(eq(placeId), any()))
        .willReturn(
            detail(
                placeId,
                new AdminPlaceArtistResponse(
                    GROUP_ID,
                    "ATEEZ",
                    null,
                    null,
                    null,
                    new LocalizedText("ATEEZ", null, null, null),
                    null,
                    new LocalizedText("Group", "그룹", null, null))));

    mockMvc
        .perform(
            put("/api/v1/admin/places/{placeId}", placeId)
                .header("X-Admin-Key", ADMIN_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    body(
                        """
                        { "artistGroupId": "%s", "descriptions": { "en": "Group", "ko": "그룹" } }
                        """
                            .formatted(GROUP_ID))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.artists[0].descriptions.en").value("Group"))
        .andExpect(jsonPath("$.artists[0].descriptions.ja").value(nullValue()));

    ArgumentCaptor<AdminPlaceRequest> captor = ArgumentCaptor.forClass(AdminPlaceRequest.class);
    verify(adminPlaceService).updatePlace(eq(placeId), captor.capture());
    assertThat(captor.getValue().artists().getFirst().descriptions().toLocalized())
        .isEqualTo(new LocalizedText("Group", "그룹", null, null));
  }

  @Test
  @DisplayName("언어별 소개 문구가 500자를 넘으면 400")
  void createPlace_descriptions500자초과_400() throws Exception {
    String tooLong = "a".repeat(501);

    mockMvc
        .perform(
            post("/api/v1/admin/places")
                .header("X-Admin-Key", ADMIN_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    body(
                        """
                        { "artistGroupId": "%s", "descriptions": { "ja": "%s" } }
                        """
                            .formatted(GROUP_ID, tooLong))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"));

    verifyNoInteractions(adminPlaceService);
  }

  @Test
  @DisplayName("어드민 상세는 언어별 원본 값을 내려준다 (빈 언어는 null 그대로)")
  void getPlace_원본값() throws Exception {
    UUID placeId = UUID.randomUUID();
    given(adminPlaceService.getPlace(placeId))
        .willReturn(
            detail(
                placeId,
                new AdminPlaceArtistResponse(
                    GROUP_ID,
                    "ATEEZ",
                    ARTIST_ID,
                    "SAN",
                    "산 생일",
                    new LocalizedText("ATEEZ", null, null, null),
                    new LocalizedText("SAN", null, null, null),
                    new LocalizedText("Birthday", null, null, null))));

    mockMvc
        .perform(get("/api/v1/admin/places/{placeId}", placeId).header("X-Admin-Key", ADMIN_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.artists[0].description").value("산 생일"))
        .andExpect(jsonPath("$.artists[0].descriptions.en").value("Birthday"))
        .andExpect(jsonPath("$.artists[0].descriptions.ko").value(nullValue()));
  }
}
