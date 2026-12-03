package com.seoulaim.domain.place.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.seoulaim.domain.artist.dto.ArtistWithGroupResponse;
import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.place.dto.PlaceSuggestionCreateRequest;
import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import com.seoulaim.domain.place.repository.PlaceSuggestionRepository;
import com.seoulaim.domain.user.dto.UserResponse;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlaceSuggestionServiceTest {

  // KST 2026-12-03 00:30 → 하루의 시작은 2026-12-02T15:00Z
  private static final Instant NOW = Instant.parse("2026-12-02T15:30:00Z");
  private static final Instant KST_START_OF_DAY = Instant.parse("2026-12-02T15:00:00Z");
  private static final UUID USER_ID = UUID.randomUUID();
  private static final UUID SAN = UUID.randomUUID();
  private static final UUID YEOSANG = UUID.randomUUID();

  @Mock private PlaceSuggestionRepository placeSuggestionRepository;
  @Mock private ArtistService artistService;
  @Mock private UserService userService;

  private PlaceSuggestionService placeSuggestionService;

  @BeforeEach
  void setUp() {
    placeSuggestionService =
        new PlaceSuggestionService(
            placeSuggestionRepository,
            artistService,
            userService,
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private static ArtistWithGroupResponse artist(UUID id) {
    return new ArtistWithGroupResponse(
        id,
        "SAN",
        "산",
        null,
        null,
        null,
        new ArtistWithGroupResponse.GroupSummary(UUID.randomUUID(), "ATEEZ", "에이티즈"));
  }

  private static PlaceSuggestionCreateRequest request(List<UUID> artistIds) {
    return new PlaceSuggestionCreateRequest(
        artistIds, "  Cheongeoram  ", "  Gopchang spot  ", "  97 Mangwon-ro  ");
  }

  @Test
  @DisplayName("정상 제보는 공백을 지우고 RECEIVED 로 저장하며 Accept-Language 의 언어를 쓴다")
  void submit_정상_저장() {
    given(artistService.findArtistsWithGroup(List.of(SAN, YEOSANG)))
        .willReturn(List.of(artist(YEOSANG), artist(SAN)));
    given(
            placeSuggestionRepository.countByUserIdAndCreatedAtGreaterThanEqual(
                USER_ID, KST_START_OF_DAY))
        .willReturn(9L);
    given(placeSuggestionRepository.save(any()))
        .willAnswer(invocation -> invocation.getArgument(0));

    UUID id =
        placeSuggestionService
            .submit(USER_ID, "zh-CN,zh;q=0.9,en;q=0.8", request(List.of(SAN, YEOSANG)))
            .id();

    ArgumentCaptor<PlaceSuggestion> captor = ArgumentCaptor.forClass(PlaceSuggestion.class);
    verify(placeSuggestionRepository).lockForUser(USER_ID);
    verify(placeSuggestionRepository).save(captor.capture());
    PlaceSuggestion saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(id);
    assertThat(saved.getUserId()).isEqualTo(USER_ID);
    assertThat(saved.getArtistIds()).containsExactly(SAN, YEOSANG);
    assertThat(saved.getName()).isEqualTo("Cheongeoram");
    assertThat(saved.getStory()).isEqualTo("Gopchang spot");
    assertThat(saved.getLocationText()).isEqualTo("97 Mangwon-ro");
    assertThat(saved.getLanguage()).isEqualTo("zh");
    assertThat(saved.getStatus()).isEqualTo(PlaceSuggestionStatus.RECEIVED);
    verify(userService, never()).getUserProfile(any());
  }

  @Test
  @DisplayName("Accept-Language 에 지원 언어가 없으면 회원 언어 설정을 쓰고, 빈 사연은 null")
  void submit_헤더없음_회원언어() {
    given(artistService.findArtistsWithGroup(List.of(SAN))).willReturn(List.of(artist(SAN)));
    given(userService.getUserProfile(USER_ID))
        .willReturn(new UserResponse(USER_ID, "a@b.com", "Sora", null, "ja"));
    given(placeSuggestionRepository.save(any()))
        .willAnswer(invocation -> invocation.getArgument(0));

    placeSuggestionService.submit(
        USER_ID, "fr-FR", new PlaceSuggestionCreateRequest(List.of(SAN), "Cafe", "  ", "Seoul"));

    ArgumentCaptor<PlaceSuggestion> captor = ArgumentCaptor.forClass(PlaceSuggestion.class);
    verify(placeSuggestionRepository).save(captor.capture());
    assertThat(captor.getValue().getLanguage()).isEqualTo("ja");
    assertThat(captor.getValue().getStory()).isNull();
  }

  @Test
  @DisplayName("없는 멤버가 섞이면 400 COMMON_INVALID_REQUEST, fields.artistIds")
  void submit_없는멤버_400() {
    given(artistService.findArtistsWithGroup(List.of(SAN, YEOSANG)))
        .willReturn(List.of(artist(SAN)));

    assertThatThrownBy(
            () -> placeSuggestionService.submit(USER_ID, "en", request(List.of(SAN, YEOSANG))))
        .isInstanceOfSatisfying(
            BusinessException.class,
            exception -> {
              assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COMMON_INVALID_REQUEST);
              assertThat(exception.getFields()).containsKey("artistIds");
            });
    verify(placeSuggestionRepository, never()).save(any());
  }

  @Test
  @DisplayName("같은 멤버를 두 번 보내면 400 fields.artistIds")
  void submit_중복멤버_400() {
    assertThatThrownBy(
            () -> placeSuggestionService.submit(USER_ID, "en", request(List.of(SAN, SAN))))
        .isInstanceOfSatisfying(
            BusinessException.class,
            exception -> assertThat(exception.getFields()).containsKey("artistIds"));
    verify(artistService, never()).findArtistsWithGroup(anyCollection());
  }

  @Test
  @DisplayName("오늘(KST) 이미 10건이면 429 PLACE_SUGGESTION_LIMIT_EXCEEDED")
  void submit_하루10건초과_429() {
    given(artistService.findArtistsWithGroup(List.of(SAN))).willReturn(List.of(artist(SAN)));
    given(
            placeSuggestionRepository.countByUserIdAndCreatedAtGreaterThanEqual(
                USER_ID, KST_START_OF_DAY))
        .willReturn(10L);

    assertThatThrownBy(() -> placeSuggestionService.submit(USER_ID, "ko", request(List.of(SAN))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_SUGGESTION_LIMIT_EXCEEDED);
    verify(placeSuggestionRepository).lockForUser(USER_ID);
    verify(placeSuggestionRepository, never()).save(any());
  }

  @Test
  @DisplayName("Accept-Language 는 가중치 순으로 첫 지원 언어, 형식이 틀리면 null")
  void languageOf_파싱() {
    assertThat(PlaceSuggestionService.languageOf("ko-KR,ko;q=0.9")).isEqualTo("ko");
    assertThat(PlaceSuggestionService.languageOf("fr;q=1.0,ja;q=0.5")).isEqualTo("ja");
    assertThat(PlaceSuggestionService.languageOf("en;q=0.1,zh-Hans;q=0.8")).isEqualTo("zh");
    assertThat(PlaceSuggestionService.languageOf("*")).isNull();
    assertThat(PlaceSuggestionService.languageOf(";;;")).isNull();
    assertThat(PlaceSuggestionService.languageOf(null)).isNull();
  }
}
