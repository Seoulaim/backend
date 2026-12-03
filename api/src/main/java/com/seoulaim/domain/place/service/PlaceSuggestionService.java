package com.seoulaim.domain.place.service;

import com.seoulaim.domain.artist.dto.ArtistWithGroupResponse;
import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.place.dto.PlaceSuggestionCreateRequest;
import com.seoulaim.domain.place.dto.PlaceSuggestionCreateResponse;
import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.repository.PlaceSuggestionRepository;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 장소 제보 접수 (A-5). 어드민 검토는 AdminPlaceSuggestionService.
 *
 * <ul>
 *   <li>멤버는 ArtistService 로 존재를 확인한다. 없는 멤버가 섞이면 400 fields.artistIds
 *   <li>회원별 하루(KST 날짜) {@value #DAILY_LIMIT}건. 넘으면 429 PLACE_SUGGESTION_LIMIT_EXCEEDED
 *   <li>language 는 Accept-Language 에서 지원 언어를 찾고, 없으면 회원 언어 설정
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlaceSuggestionService {

  static final int DAILY_LIMIT = 10;
  static final Set<String> LANGUAGES = Set.of("en", "ko", "zh", "ja");
  private static final String DEFAULT_LANGUAGE = "en";
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private final PlaceSuggestionRepository placeSuggestionRepository;
  private final ArtistService artistService;
  private final UserService userService;
  private final Clock clock;

  @Transactional
  public PlaceSuggestionCreateResponse submit(
      UUID userId, String acceptLanguage, PlaceSuggestionCreateRequest request) {
    List<UUID> artistIds = request.artistIds();
    validateArtists(artistIds);
    String language = resolveLanguage(userId, acceptLanguage);

    // 같은 회원의 동시 제출은 잠금 후 건수를 다시 세므로 한도를 넘지 않는다
    placeSuggestionRepository.lockForUser(userId);
    Instant startOfToday = LocalDate.now(clock.withZone(KST)).atStartOfDay(KST).toInstant();
    if (placeSuggestionRepository.countByUserIdAndCreatedAtGreaterThanEqual(userId, startOfToday)
        >= DAILY_LIMIT) {
      throw new BusinessException(ErrorCode.PLACE_SUGGESTION_LIMIT_EXCEEDED);
    }

    PlaceSuggestion suggestion =
        placeSuggestionRepository.save(
            PlaceSuggestion.create(
                userId,
                artistIds,
                request.name().strip(),
                blankToNull(request.story()),
                request.location().strip(),
                language));
    return new PlaceSuggestionCreateResponse(suggestion.getId());
  }

  // 개수(1~5)·null 원소는 요청 DTO 에서 검증
  private void validateArtists(List<UUID> artistIds) {
    if (new HashSet<>(artistIds).size() != artistIds.size()) {
      throw invalidArtists("중복된 멤버가 있습니다");
    }
    Set<UUID> existing =
        artistService.findArtistsWithGroup(artistIds).stream()
            .map(ArtistWithGroupResponse::id)
            .collect(Collectors.toSet());
    if (!existing.containsAll(artistIds)) {
      throw invalidArtists("없는 멤버가 있습니다");
    }
  }

  private String resolveLanguage(UUID userId, String acceptLanguage) {
    String fromHeader = languageOf(acceptLanguage);
    if (fromHeader != null) {
      return fromHeader;
    }
    String locale = userService.getUserProfile(userId).locale();
    return locale != null && LANGUAGES.contains(locale) ? locale : DEFAULT_LANGUAGE;
  }

  /** Accept-Language 에서 가중치 순으로 처음 나오는 지원 언어 ("zh-CN" → zh). 없거나 형식이 틀리면 null. */
  static String languageOf(String acceptLanguage) {
    if (acceptLanguage == null || acceptLanguage.isBlank()) {
      return null;
    }
    List<Locale.LanguageRange> ranges;
    try {
      ranges = Locale.LanguageRange.parse(acceptLanguage);
    } catch (IllegalArgumentException exception) {
      return null;
    }
    return ranges.stream()
        .map(range -> range.getRange().split("-", 2)[0].toLowerCase(Locale.ROOT))
        .filter(LANGUAGES::contains)
        .findFirst()
        .orElse(null);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static BusinessException invalidArtists(String message) {
    return new BusinessException(ErrorCode.COMMON_INVALID_REQUEST, Map.of("artistIds", message));
  }
}
