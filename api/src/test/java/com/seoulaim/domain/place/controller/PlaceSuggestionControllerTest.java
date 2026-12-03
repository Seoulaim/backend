package com.seoulaim.domain.place.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seoulaim.domain.place.dto.PlaceSuggestionCreateResponse;
import com.seoulaim.domain.place.service.PlaceSuggestionService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import com.seoulaim.global.security.SecurityTestConfig;
import com.seoulaim.global.security.TestAccessTokens;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(PlaceSuggestionController.class)
@Import(SecurityTestConfig.class)
class PlaceSuggestionControllerTest {

  private static final String BODY =
      """
      {"artistIds":[%s],"name":"%s","story":"Filmed here","location":%s}
      """;

  @Autowired private MockMvc mockMvc;
  @Autowired private TestAccessTokens tokens;
  @MockitoBean private PlaceSuggestionService placeSuggestionService;

  private static String ids(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> "\"" + UUID.randomUUID() + "\"")
        .collect(Collectors.joining(","));
  }

  private ResultActions submit(UUID userId, String body) throws Exception {
    return mockMvc.perform(
        post("/api/v1/place-suggestions")
            .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId))
            .header(HttpHeaders.ACCEPT_LANGUAGE, "ko-KR")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("정상 제보는 201 과 id, Accept-Language 를 서비스에 넘긴다")
  void submit_정상_201() throws Exception {
    UUID userId = UUID.randomUUID();
    UUID id = UUID.randomUUID();
    given(placeSuggestionService.submit(eq(userId), eq("ko-KR"), any()))
        .willReturn(new PlaceSuggestionCreateResponse(id));

    submit(userId, BODY.formatted(ids(2), "Cheongeoram", "\"97 Mangwon-ro\""))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(id.toString()));
  }

  @Test
  @DisplayName("멤버 0개는 400 fields.artistIds")
  void submit_멤버0개_400() throws Exception {
    submit(UUID.randomUUID(), BODY.formatted("", "Cafe", "\"Seoul\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"))
        .andExpect(jsonPath("$.fields.artistIds").exists());
    verify(placeSuggestionService, never()).submit(any(), any(), any());
  }

  @Test
  @DisplayName("멤버 6개는 400 fields.artistIds")
  void submit_멤버6개_400() throws Exception {
    submit(UUID.randomUUID(), BODY.formatted(ids(6), "Cafe", "\"Seoul\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.artistIds").exists());
  }

  @Test
  @DisplayName("이름 61자는 400 fields.name")
  void submit_이름61자_400() throws Exception {
    submit(UUID.randomUUID(), BODY.formatted(ids(1), "a".repeat(61), "\"Seoul\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.name").exists());
  }

  @Test
  @DisplayName("위치가 없으면 400 fields.location")
  void submit_위치누락_400() throws Exception {
    submit(UUID.randomUUID(), BODY.formatted(ids(1), "Cafe", "null"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.location").exists());
  }

  @Test
  @DisplayName("없는 멤버면 서비스의 400 fields.artistIds 를 그대로 내려준다")
  void submit_없는멤버_400() throws Exception {
    UUID userId = UUID.randomUUID();
    given(placeSuggestionService.submit(eq(userId), any(), any()))
        .willThrow(
            new BusinessException(
                ErrorCode.COMMON_INVALID_REQUEST, Map.of("artistIds", "없는 멤버가 있습니다")));

    submit(userId, BODY.formatted(ids(1), "Cafe", "\"Seoul\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.artistIds").value("없는 멤버가 있습니다"));
  }

  @Test
  @DisplayName("하루 10건을 넘으면 429 PLACE_SUGGESTION_LIMIT_EXCEEDED")
  void submit_하루한도_429() throws Exception {
    UUID userId = UUID.randomUUID();
    given(placeSuggestionService.submit(eq(userId), any(), any()))
        .willThrow(new BusinessException(ErrorCode.PLACE_SUGGESTION_LIMIT_EXCEEDED));

    submit(userId, BODY.formatted(ids(1), "Cafe", "\"Seoul\""))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("PLACE_SUGGESTION_LIMIT_EXCEEDED"));
  }

  @Test
  @DisplayName("토큰 없이 제보하면 401")
  void submit_비로그인_401() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/place-suggestions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY.formatted(ids(1), "Cafe", "\"Seoul\"")))
        .andExpect(status().isUnauthorized());
  }
}
