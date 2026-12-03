package com.seoulaim.domain.place.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;

import com.seoulaim.domain.artist.dto.ArtistWithGroupResponse;
import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionListResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionUpdateRequest;
import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import com.seoulaim.domain.place.repository.PlaceSuggestionRepository;
import com.seoulaim.domain.user.dto.UserResponse;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class AdminPlaceSuggestionServiceTest {

  private static final UUID USER_ID = UUID.randomUUID();
  private static final UUID SAN = UUID.randomUUID();
  private static final UUID DELETED = UUID.randomUUID();

  @Mock private PlaceSuggestionRepository placeSuggestionRepository;
  @Mock private UserService userService;
  @Mock private ArtistService artistService;

  private AdminPlaceSuggestionService adminPlaceSuggestionService;

  @BeforeEach
  void setUp() {
    adminPlaceSuggestionService =
        new AdminPlaceSuggestionService(placeSuggestionRepository, userService, artistService);
  }

  private static PlaceSuggestion suggestion() {
    return PlaceSuggestion.create(
        USER_ID, List.of(SAN, DELETED), "Cheongeoram", null, "97 Mangwon-ro", "en");
  }

  private void givenNames() {
    given(userService.findProfiles(any()))
        .willReturn(List.of(new UserResponse(USER_ID, "sora@example.com", "Sora", null, "en")));
    given(artistService.findArtistsWithGroup(anyCollection()))
        .willReturn(
            List.of(
                new ArtistWithGroupResponse(
                    SAN,
                    "SAN",
                    "산",
                    null,
                    null,
                    null,
                    new ArtistWithGroupResponse.GroupSummary(UUID.randomUUID(), "ATEEZ", "에이티즈"))));
  }

  @Test
  @DisplayName("status 필터가 있으면 그 상태만 최신순으로 조회하고 작성자 이메일을 마스킹한다")
  void getSuggestions_상태필터() {
    givenNames();
    given(
            placeSuggestionRepository.findAllByStatusOrderByCreatedAtDescIdDesc(
                PlaceSuggestionStatus.REVIEWED, PageRequest.of(0, 50)))
        .willReturn(new PageImpl<>(List.of(suggestion()), PageRequest.of(0, 50), 1));

    AdminPlaceSuggestionListResponse response =
        adminPlaceSuggestionService.getSuggestions("Reviewed", 0, 50);

    assertThat(response.totalElements()).isEqualTo(1);
    AdminPlaceSuggestionResponse item = response.items().get(0);
    assertThat(item.author().nickname()).isEqualTo("Sora");
    assertThat(item.author().emailMasked()).isEqualTo("so**@example.com");
    assertThat(item.artists())
        .extracting(AdminPlaceSuggestionResponse.Artist::id)
        .containsExactly(SAN, DELETED);
    assertThat(item.artists().get(0).artistGroupNameEn()).isEqualTo("ATEEZ");
    assertThat(item.artists().get(1).nameEn()).isNull();
    assertThat(item.location()).isEqualTo("97 Mangwon-ro");
  }

  @Test
  @DisplayName("status 가 없으면 전체를 최신순으로 조회한다")
  void getSuggestions_전체() {
    given(placeSuggestionRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(2, 10)))
        .willReturn(new PageImpl<>(List.of(), PageRequest.of(2, 10), 20));

    AdminPlaceSuggestionListResponse response =
        adminPlaceSuggestionService.getSuggestions(null, 2, 10);

    assertThat(response.items()).isEmpty();
    assertThat(response.page()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(20);
  }

  @Test
  @DisplayName("모르는 status 는 400 fields.status")
  void getSuggestions_잘못된상태_400() {
    assertThatThrownBy(() -> adminPlaceSuggestionService.getSuggestions("done", 0, 50))
        .isInstanceOfSatisfying(
            BusinessException.class,
            exception -> {
              assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COMMON_INVALID_REQUEST);
              assertThat(exception.getFields()).containsKey("status");
            });
  }

  @Test
  @DisplayName("상태와 메모를 바꾸고, 빈 메모는 지운다")
  void update_상태메모() {
    givenNames();
    PlaceSuggestion suggestion = suggestion();
    given(placeSuggestionRepository.findById(suggestion.getId()))
        .willReturn(Optional.of(suggestion));

    AdminPlaceSuggestionResponse updated =
        adminPlaceSuggestionService.update(
            suggestion.getId(), new AdminPlaceSuggestionUpdateRequest("accepted", "지도에 추가 예정"));

    assertThat(updated.status()).isEqualTo(PlaceSuggestionStatus.ACCEPTED);
    assertThat(updated.adminMemo()).isEqualTo("지도에 추가 예정");

    adminPlaceSuggestionService.update(
        suggestion.getId(), new AdminPlaceSuggestionUpdateRequest(null, ""));
    assertThat(suggestion.getStatus()).isEqualTo(PlaceSuggestionStatus.ACCEPTED);
    assertThat(suggestion.getAdminMemo()).isNull();
  }

  @Test
  @DisplayName("메모가 2000자를 넘으면 400 fields.memo, 아무것도 바꾸지 않는다")
  void update_메모초과_400() {
    PlaceSuggestion suggestion = suggestion();
    given(placeSuggestionRepository.findById(suggestion.getId()))
        .willReturn(Optional.of(suggestion));

    assertThatThrownBy(
            () ->
                adminPlaceSuggestionService.update(
                    suggestion.getId(),
                    new AdminPlaceSuggestionUpdateRequest("rejected", "a".repeat(2001))))
        .isInstanceOfSatisfying(
            BusinessException.class,
            exception -> assertThat(exception.getFields()).containsKey("memo"));
    assertThat(suggestion.getStatus()).isEqualTo(PlaceSuggestionStatus.RECEIVED);
  }

  @Test
  @DisplayName("없는 id 는 404 PLACE_SUGGESTION_NOT_FOUND")
  void update_없는id_404() {
    UUID id = UUID.randomUUID();
    given(placeSuggestionRepository.findById(id)).willReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                adminPlaceSuggestionService.update(
                    id, new AdminPlaceSuggestionUpdateRequest("reviewed", null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_SUGGESTION_NOT_FOUND);
  }
}
