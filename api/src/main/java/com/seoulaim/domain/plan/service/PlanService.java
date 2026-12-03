package com.seoulaim.domain.plan.service;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.artist.service.UserBiasService;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceEvent;
import com.seoulaim.domain.place.entity.PlaceKeyword;
import com.seoulaim.domain.place.entity.PlaceOpeningHour;
import com.seoulaim.domain.place.entity.Weekday;
import com.seoulaim.domain.place.service.KeywordService;
import com.seoulaim.domain.place.service.PlaceService;
import com.seoulaim.domain.plan.dto.CreatePlanRequest;
import com.seoulaim.domain.plan.dto.PlanDetailResponse;
import com.seoulaim.domain.plan.dto.PlanSnapshot;
import com.seoulaim.domain.plan.dto.PlanSummaryResponse;
import com.seoulaim.domain.plan.dto.RecommendDatesRequest;
import com.seoulaim.domain.plan.dto.RecommendDatesResponse;
import com.seoulaim.domain.plan.entity.PlanArtist;
import com.seoulaim.domain.plan.entity.PlanDay;
import com.seoulaim.domain.plan.entity.PlanItem;
import com.seoulaim.domain.plan.entity.TravelPlan;
import com.seoulaim.domain.plan.repository.PlanArtistRepository;
import com.seoulaim.domain.plan.repository.PlanDayRepository;
import com.seoulaim.domain.plan.repository.PlanItemRepository;
import com.seoulaim.domain.plan.repository.TravelPlanRepository;
import com.seoulaim.domain.plan.service.PlanRecommender.Candidate;
import com.seoulaim.domain.plan.service.PlanRecommender.Stop;
import com.seoulaim.domain.user.entity.User;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 여행 일정 추천·생성·조회·삭제
 *
 * <ul>
 *   <li>날짜 기준은 KST
 *   <li>입력한 bias 는 plan_artists 에 저장 (일정 bias 태그 기준), 키워드는 저장하지 않음
 *   <li>사용자당 일정 1개, 있으면 PLAN_EXISTS
 * </ul>
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PlanService {

  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private static final int MAX_PERIOD_DAYS = 30;
  private static final String TITLE_SUFFIX = "'s Travel";
  // 사용자당 보유 가능 일정 수 (요금제 도입 전 1개)
  private static final int MAX_PLANS_PER_USER = 1;

  private final TravelPlanRepository travelPlanRepository;
  private final PlanDayRepository planDayRepository;
  private final PlanItemRepository planItemRepository;
  private final PlanArtistRepository planArtistRepository;
  private final UserService userService;
  private final ArtistService artistService;
  private final UserBiasService userBiasService;
  private final KeywordService keywordService;
  private final PlaceService placeService;
  private final PlanRecommender planRecommender;
  private final Clock clock;

  // 기간 안에서 bias 관련 이벤트가 가장 많은 날 dayCount 개 (동점이면 빠른 날)
  public RecommendDatesResponse recommendDates(UUID userId, RecommendDatesRequest request) {
    LocalDate startDate = request.startDate();
    LocalDate endDate = request.endDate();
    validatePeriod(startDate, endDate);
    if (request.dayCount() > ChronoUnit.DAYS.between(startDate, endDate) + 1) {
      throw new BusinessException(ErrorCode.PLAN_INVALID_PERIOD);
    }

    List<UUID> artistIds =
        request.artistIdsOrEmpty().isEmpty()
            ? userBiasService.findMyBiasArtistIds(userId)
            : request.artistIdsOrEmpty();
    List<LocalDate> dates = startDate.datesUntil(endDate.plusDays(1)).toList();

    Map<LocalDate, Long> eventCounts = new HashMap<>();
    if (!artistIds.isEmpty()) {
      List<Artist> artists = artistService.getArtistsWithGroup(artistIds);
      Set<UUID> placeIds =
          placeService.findArtistPlacesByArtists(artistIds, groupIds(artists)).stream()
              .map(ArtistPlace::getPlace)
              .filter(Place::isVisible)
              .map(Place::getId)
              .collect(Collectors.toSet());
      for (PlaceEvent event : placeService.findEventsInPeriod(placeIds, startDate, endDate)) {
        dates.stream()
            .filter(event::isOngoingOn)
            .forEach(date -> eventCounts.merge(date, 1L, Long::sum));
      }
    }

    List<LocalDate> picked =
        dates.stream()
            .sorted(
                Comparator.<LocalDate, Long>comparing(date -> eventCounts.getOrDefault(date, 0L))
                    .reversed()
                    .thenComparing(Comparator.naturalOrder()))
            .limit(request.dayCount())
            .sorted()
            .toList();
    return new RecommendDatesResponse(picked);
  }

  @Transactional
  public PlanDetailResponse createPlan(UUID userId, CreatePlanRequest request) {
    LocalDate startDate = request.startDate();
    LocalDate endDate = request.endDate();
    validatePeriod(startDate, endDate);

    List<LocalDate> visitDates = request.visitDates().stream().sorted().toList();
    if (new HashSet<>(visitDates).size() != visitDates.size()) {
      throw new BusinessException(ErrorCode.COMMON_INVALID_REQUEST);
    }
    if (visitDates.stream().anyMatch(date -> date.isBefore(startDate) || date.isAfter(endDate))) {
      throw new BusinessException(ErrorCode.PLAN_VISIT_DATE_OUT_OF_PERIOD);
    }

    // 사용자 행 잠금 후 보유 개수 확인 → 동시 요청으로 2개 생성 방지
    User user =
        travelPlanRepository
            .findUserForUpdate(userId)
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    if (travelPlanRepository.countByUserId(userId) >= MAX_PLANS_PER_USER) {
      throw new BusinessException(ErrorCode.PLAN_EXISTS);
    }

    List<Artist> artists = artistService.getArtistsWithGroup(request.artistIds());
    List<UUID> keywordIds = request.keywordIdsOrEmpty();
    keywordService.validateKeywordsExist(keywordIds);

    Map<LocalDate, List<Stop>> schedule =
        planRecommender.recommend(
            buildCandidates(artists, keywordIds, startDate, endDate), visitDates);
    if (schedule.values().stream().allMatch(List::isEmpty)) {
      throw new BusinessException(ErrorCode.PLAN_NO_CANDIDATE_PLACE);
    }

    TravelPlan plan = travelPlanRepository.save(TravelPlan.create(user, startDate, endDate));
    savePlanArtists(plan, request.artistIds(), artists);
    int dayNumber = 1;
    for (Map.Entry<LocalDate, List<Stop>> entry : schedule.entrySet()) {
      PlanDay day = planDayRepository.save(PlanDay.create(plan, dayNumber++, entry.getKey()));
      int sequence = 1;
      for (Stop stop : entry.getValue()) {
        planItemRepository.save(PlanItem.create(day, stop.place(), sequence++, stop.arrivalTime()));
      }
    }
    return getPlanDetail(userId, plan.getId());
  }

  public CursorPageResponse<PlanSummaryResponse> findPlans(UUID userId, String cursor, int size) {
    Limit limit = Limit.of(size + 1);
    List<TravelPlan> plans =
        cursor == null || cursor.isBlank()
            ? travelPlanRepository.findAllByUserIdOrderByIdDesc(userId, limit)
            : travelPlanRepository.findAllByUserIdAndIdLessThanOrderByIdDesc(
                userId, parseCursor(cursor), limit);

    boolean hasNext = plans.size() > size;
    List<TravelPlan> page = hasNext ? plans.subList(0, size) : plans;
    if (page.isEmpty()) {
      return new CursorPageResponse<>(List.of(), null);
    }

    Map<UUID, Long> dayCounts =
        planDayRepository.countByPlanIds(page.stream().map(TravelPlan::getId).toList()).stream()
            .collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));
    String title = titleOf(userId);

    List<PlanSummaryResponse> items =
        page.stream()
            .map(
                plan ->
                    new PlanSummaryResponse(
                        plan.getId(),
                        title,
                        plan.getStartDate(),
                        plan.getEndDate(),
                        dayCounts.getOrDefault(plan.getId(), 0L).intValue(),
                        plan.getCreatedAt()))
            .toList();
    String nextCursor = hasNext ? page.getLast().getId().toString() : null;
    return new CursorPageResponse<>(items, nextCursor);
  }

  public PlanDetailResponse getPlanDetail(UUID userId, UUID planId) {
    TravelPlan plan = getOwnedPlan(userId, planId);
    List<PlanDay> days = planDayRepository.findAllByPlanIdOrderByDayNumberAsc(planId);
    List<PlanItem> items = planItemRepository.findAllWithPlaceByPlanId(planId);
    Set<UUID> placeIds =
        items.stream().map(item -> item.getPlace().getId()).collect(Collectors.toSet());
    Map<UUID, List<PlanItem>> itemsByDayId =
        items.stream().collect(Collectors.groupingBy(item -> item.getPlanDay().getId()));

    return PlanDetailResponse.of(
        plan,
        titleOf(userId),
        planArtistRepository.findAllWithArtistByPlanId(planId),
        days,
        itemsByDayId,
        placeService.findImageKeysByPlaceIds(placeIds),
        placeService.findArtistPlacesByPlaceIds(placeIds),
        placeService.findKeywordCodesByPlaceIds(placeIds));
  }

  // 만족도 조사(survey) 도메인용: 일정 보유 여부, 최신 일정 요약, 일정 보유 사용자 수
  public boolean hasPlan(UUID userId) {
    return travelPlanRepository.existsByUserId(userId);
  }

  public Optional<PlanSnapshot> findLatestPlanSnapshot(UUID userId) {
    return travelPlanRepository
        .findFirstByUserIdOrderByIdDesc(userId)
        .map(
            plan -> {
              int dayCount =
                  planDayRepository.countByPlanIds(List.of(plan.getId())).stream()
                      .findFirst()
                      .map(row -> ((Long) row[1]).intValue())
                      .orElse(0);
              int placeCount = (int) planItemRepository.countDistinctPlacesByPlanId(plan.getId());
              return new PlanSnapshot(
                  plan.getId(), plan.getStartDate(), plan.getEndDate(), dayCount, placeCount);
            });
  }

  public long countPlanCreators() {
    return travelPlanRepository.countDistinctUsers();
  }

  @Transactional
  public void deletePlan(UUID userId, UUID planId) {
    TravelPlan plan = getOwnedPlan(userId, planId);
    deleteChildren(planId);
    travelPlanRepository.delete(plan);
  }

  // 회원 탈퇴용: 그 사용자의 일정 전부 삭제
  @Transactional
  public void deleteAllPlansOfUser(UUID userId) {
    List<TravelPlan> plans = travelPlanRepository.findAllByUserId(userId);
    for (TravelPlan plan : plans) {
      deleteChildren(plan.getId());
    }
    travelPlanRepository.deleteAll(plans);
  }

  private void deleteChildren(UUID planId) {
    planItemRepository.deleteAllByPlanId(planId);
    planDayRepository.deleteAllByPlanId(planId);
    planArtistRepository.deleteAllByPlanId(planId);
  }

  // 요청한 artistIds 순서대로 저장 (중복 id 는 한 번만)
  private void savePlanArtists(TravelPlan plan, List<UUID> artistIds, List<Artist> artists) {
    Map<UUID, Artist> artistsById =
        artists.stream().collect(Collectors.toMap(Artist::getId, artist -> artist));
    int order = 0;
    for (UUID artistId : new LinkedHashSet<>(artistIds)) {
      planArtistRepository.save(PlanArtist.create(plan, artistsById.get(artistId), order++));
    }
  }

  // 아티스트 연결 + 키워드 일치 장소를 모아 점수 합산. 숨김 장소 제외
  private List<Candidate> buildCandidates(
      List<Artist> artists, List<UUID> keywordIds, LocalDate startDate, LocalDate endDate) {
    Map<UUID, Place> places = new LinkedHashMap<>();
    Map<UUID, Integer> scores = new HashMap<>();

    List<UUID> artistIds = artists.stream().map(Artist::getId).toList();
    for (ArtistPlace artistPlace :
        placeService.findArtistPlacesByArtists(artistIds, groupIds(artists))) {
      Place place = artistPlace.getPlace();
      if (!place.isVisible()) {
        continue;
      }
      places.putIfAbsent(place.getId(), place);
      int score =
          artistPlace.getArtist() == null
              ? PlanRecommender.GROUP_SCORE
              : PlanRecommender.ARTIST_SCORE;
      scores.merge(place.getId(), score, Integer::sum);
    }
    for (PlaceKeyword placeKeyword : placeService.findPlaceKeywordsByKeywords(keywordIds)) {
      Place place = placeKeyword.getPlace();
      if (!place.isVisible()) {
        continue;
      }
      places.putIfAbsent(place.getId(), place);
      scores.merge(place.getId(), PlanRecommender.KEYWORD_SCORE, Integer::sum);
    }

    Set<UUID> placeIds = places.keySet();
    Map<UUID, List<PlaceEvent>> eventsByPlaceId =
        placeService.findEventsInPeriod(placeIds, startDate, endDate).stream()
            .collect(Collectors.groupingBy(event -> event.getPlace().getId()));
    Set<UUID> periodLimitedIds = placeService.findPeriodLimitedPlaceIds(placeIds);
    Map<UUID, Map<Weekday, PlaceOpeningHour>> hoursByPlaceId =
        placeService.findOpeningHoursByPlaceIds(placeIds);
    Map<UUID, Set<String>> keywordCodesByPlaceId =
        placeService.findKeywordCodesByPlaceIds(placeIds);

    return places.values().stream()
        .map(
            place -> {
              Set<String> codes = keywordCodesByPlaceId.getOrDefault(place.getId(), Set.of());
              return new Candidate(
                  place,
                  scores.get(place.getId()),
                  eventsByPlaceId.getOrDefault(place.getId(), List.of()),
                  periodLimitedIds.contains(place.getId()),
                  hoursByPlaceId.getOrDefault(place.getId(), Map.of()),
                  PlaceKind.from(codes),
                  PlaceKind.isPremium(codes));
            })
        .toList();
  }

  private Set<UUID> groupIds(List<Artist> artists) {
    return artists.stream()
        .map(artist -> artist.getArtistGroup().getId())
        .collect(Collectors.toSet());
  }

  // 시작일은 오늘(KST) 이후, 종료일은 시작일 이후, 최대 30일
  private void validatePeriod(LocalDate startDate, LocalDate endDate) {
    LocalDate today = LocalDate.ofInstant(clock.instant(), KST);
    if (startDate.isBefore(today)
        || endDate.isBefore(startDate)
        || ChronoUnit.DAYS.between(startDate, endDate) + 1 > MAX_PERIOD_DAYS) {
      throw new BusinessException(ErrorCode.PLAN_INVALID_PERIOD);
    }
  }

  // 없는 일정과 다른 유저의 일정은 같은 응답 (존재 여부 노출 방지)
  private TravelPlan getOwnedPlan(UUID userId, UUID planId) {
    return travelPlanRepository
        .findByIdAndUserId(planId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.PLAN_NOT_FOUND));
  }

  private String titleOf(UUID userId) {
    return userService.getUser(userId).getNickname() + TITLE_SUFFIX;
  }

  private UUID parseCursor(String cursor) {
    try {
      return UUID.fromString(cursor);
    } catch (IllegalArgumentException exception) {
      throw new BusinessException(ErrorCode.PLAN_INVALID_CURSOR);
    }
  }
}
