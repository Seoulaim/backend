package com.seoulaim.domain.place.service;

import com.seoulaim.domain.artist.dto.ArtistWithGroupResponse;
import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionListResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionUpdateRequest;
import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import com.seoulaim.domain.place.repository.PlaceSuggestionRepository;
import com.seoulaim.domain.user.dto.UserResponse;
import com.seoulaim.domain.user.service.EmailMasker;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import com.seoulaim.global.util.AdminPaging;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 어드민 장소 제보 관리: 목록·상태·메모. 장소 등록·회원 알림·메일은 하지 않는다.
 *
 * <p>작성자는 UserService, 멤버 이름은 ArtistService 로 한 번에 불러온다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPlaceSuggestionService {

  static final int MAX_MEMO_LENGTH = 2000;
  private static final String STATUS_VALUES =
      "received | reviewed | accepted | rejected 중 하나여야 합니다";

  private final PlaceSuggestionRepository placeSuggestionRepository;
  private final UserService userService;
  private final ArtistService artistService;

  /**
   * @param status received | reviewed | accepted | rejected (대소문자 무시). null·빈 값이면 전체
   */
  public AdminPlaceSuggestionListResponse getSuggestions(String status, int page, int size) {
    AdminPaging.validate(page, size);
    PageRequest pageable = PageRequest.of(page, size);
    Page<PlaceSuggestion> suggestions =
        status == null || status.isBlank()
            ? placeSuggestionRepository.findAllByOrderByCreatedAtDescIdDesc(pageable)
            : placeSuggestionRepository.findAllByStatusOrderByCreatedAtDescIdDesc(
                parseStatus(status), pageable);
    return new AdminPlaceSuggestionListResponse(
        toResponses(suggestions.getContent()), page, size, suggestions.getTotalElements());
  }

  /** 보낸 값만 바꾸고 갱신된 1건을 돌려준다. 없으면 PLACE_SUGGESTION_NOT_FOUND. */
  @Transactional
  public AdminPlaceSuggestionResponse update(
      UUID suggestionId, AdminPlaceSuggestionUpdateRequest request) {
    PlaceSuggestion suggestion =
        placeSuggestionRepository
            .findById(suggestionId)
            .orElseThrow(() -> new BusinessException(ErrorCode.PLACE_SUGGESTION_NOT_FOUND));
    PlaceSuggestionStatus status = request.status() == null ? null : parseStatus(request.status());
    String memo = request.memo();
    if (memo != null && memo.codePointCount(0, memo.length()) > MAX_MEMO_LENGTH) {
      throw new BusinessException(
          ErrorCode.COMMON_INVALID_REQUEST,
          Map.of("memo", "메모는 " + MAX_MEMO_LENGTH + "자 이하여야 합니다"));
    }
    if (status != null) {
      suggestion.changeStatus(status);
    }
    if (memo != null) {
      suggestion.changeAdminMemo(memo);
    }
    return toResponses(List.of(suggestion)).get(0);
  }

  private List<AdminPlaceSuggestionResponse> toResponses(List<PlaceSuggestion> suggestions) {
    Map<UUID, UserResponse> authors =
        userService
            .findProfiles(suggestions.stream().map(PlaceSuggestion::getUserId).toList())
            .stream()
            .collect(Collectors.toMap(UserResponse::id, Function.identity()));
    Map<UUID, ArtistWithGroupResponse> artists =
        artistService
            .findArtistsWithGroup(
                suggestions.stream()
                    .map(PlaceSuggestion::getArtistIds)
                    .flatMap(Collection::stream)
                    .distinct()
                    .toList())
            .stream()
            .collect(Collectors.toMap(ArtistWithGroupResponse::id, Function.identity()));
    return suggestions.stream()
        .map(
            suggestion ->
                new AdminPlaceSuggestionResponse(
                    suggestion.getId(),
                    author(suggestion.getUserId(), authors.get(suggestion.getUserId())),
                    suggestion.getArtistIds().stream()
                        .map(id -> artist(id, artists.get(id)))
                        .toList(),
                    suggestion.getName(),
                    suggestion.getStory(),
                    suggestion.getLocationText(),
                    suggestion.getLanguage(),
                    suggestion.getStatus(),
                    suggestion.getAdminMemo(),
                    suggestion.getCreatedAt()))
        .toList();
  }

  private static AdminPlaceSuggestionResponse.Author author(UUID userId, UserResponse profile) {
    return profile == null
        ? new AdminPlaceSuggestionResponse.Author(userId, null, null)
        : new AdminPlaceSuggestionResponse.Author(
            userId, profile.nickname(), EmailMasker.mask(profile.email()));
  }

  // 삭제된 멤버는 id 만
  private static AdminPlaceSuggestionResponse.Artist artist(
      UUID artistId, ArtistWithGroupResponse artist) {
    if (artist == null) {
      return new AdminPlaceSuggestionResponse.Artist(artistId, null, null, null, null, null);
    }
    ArtistWithGroupResponse.GroupSummary group = artist.artistGroup();
    return new AdminPlaceSuggestionResponse.Artist(
        artistId, artist.nameEn(), artist.nameKo(), group.id(), group.nameEn(), group.nameKo());
  }

  private static PlaceSuggestionStatus parseStatus(String status) {
    return PlaceSuggestionStatus.parse(status)
        .orElseThrow(
            () ->
                new BusinessException(
                    ErrorCode.COMMON_INVALID_REQUEST, Map.of("status", STATUS_VALUES)));
  }
}
