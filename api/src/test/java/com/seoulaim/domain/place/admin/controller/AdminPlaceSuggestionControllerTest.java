package com.seoulaim.domain.place.admin.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionListResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionResponse;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import com.seoulaim.domain.place.service.AdminPlaceSuggestionService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import com.seoulaim.global.security.SecurityTestConfig;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminPlaceSuggestionController.class)
@Import(SecurityTestConfig.class)
@TestPropertySource(properties = "app.admin.key=test-admin-key")
class AdminPlaceSuggestionControllerTest {

  private static final String ADMIN_KEY = "test-admin-key";

  @Autowired private MockMvc mockMvc;
  @MockitoBean private AdminPlaceSuggestionService adminPlaceSuggestionService;

  private static AdminPlaceSuggestionResponse suggestion(UUID id, PlaceSuggestionStatus status) {
    return new AdminPlaceSuggestionResponse(
        id,
        new AdminPlaceSuggestionResponse.Author(UUID.randomUUID(), "Sora", "so**@example.com"),
        List.of(
            new AdminPlaceSuggestionResponse.Artist(
                UUID.randomUUID(), "SAN", "산", UUID.randomUUID(), "ATEEZ", "에이티즈")),
        "Cheongeoram",
        "Gopchang spot",
        "97 Mangwon-ro",
        "en",
        status,
        status == PlaceSuggestionStatus.RECEIVED ? null : "확인함",
        Instant.parse("2026-12-03T01:00:00Z"));
  }

  @Test
  @DisplayName("목록은 page 형태로 내려주고 status 는 소문자, status·page·size 를 넘긴다")
  void getSuggestions_페이지() throws Exception {
    given(adminPlaceSuggestionService.getSuggestions("received", 1, 20))
        .willReturn(
            new AdminPlaceSuggestionListResponse(
                List.of(suggestion(UUID.randomUUID(), PlaceSuggestionStatus.RECEIVED)), 1, 20, 21));

    mockMvc
        .perform(
            get("/api/v1/admin/place-suggestions")
                .param("status", "received")
                .param("page", "1")
                .param("size", "20")
                .header("X-Admin-Key", ADMIN_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(20))
        .andExpect(jsonPath("$.totalElements").value(21))
        .andExpect(jsonPath("$.items[0].status").value("received"))
        .andExpect(jsonPath("$.items[0].author.emailMasked").value("so**@example.com"))
        .andExpect(jsonPath("$.items[0].artists[0].artistGroupNameKo").value("에이티즈"))
        .andExpect(jsonPath("$.items[0].location").value("97 Mangwon-ro"));
  }

  @Test
  @DisplayName("상태·메모 변경은 갱신된 1건을 반환한다")
  void update_갱신() throws Exception {
    UUID id = UUID.randomUUID();
    given(adminPlaceSuggestionService.update(eq(id), any()))
        .willReturn(suggestion(id, PlaceSuggestionStatus.ACCEPTED));

    mockMvc
        .perform(
            patch("/api/v1/admin/place-suggestions/{id}", id)
                .header("X-Admin-Key", ADMIN_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"accepted\",\"memo\":\"확인함\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("accepted"))
        .andExpect(jsonPath("$.adminMemo").value("확인함"));
  }

  @Test
  @DisplayName("없는 id 는 404 PLACE_SUGGESTION_NOT_FOUND")
  void update_없는id_404() throws Exception {
    UUID id = UUID.randomUUID();
    given(adminPlaceSuggestionService.update(eq(id), any()))
        .willThrow(new BusinessException(ErrorCode.PLACE_SUGGESTION_NOT_FOUND));

    mockMvc
        .perform(
            patch("/api/v1/admin/place-suggestions/{id}", id)
                .header("X-Admin-Key", ADMIN_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"reviewed\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PLACE_SUGGESTION_NOT_FOUND"));
  }

  @Test
  @DisplayName("X-Admin-Key 가 없으면 403 (어드민 공통 규칙)")
  void getSuggestions_키없음_403() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/place-suggestions"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_ACCESS_DENIED"));
  }
}
