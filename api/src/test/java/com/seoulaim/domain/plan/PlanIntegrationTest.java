package com.seoulaim.domain.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.artist.repository.ArtistGroupRepository;
import com.seoulaim.domain.artist.repository.ArtistRepository;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.Keyword;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.entity.PlaceEvent;
import com.seoulaim.domain.place.entity.PlaceKeyword;
import com.seoulaim.domain.place.entity.PlaceOpeningHour;
import com.seoulaim.domain.place.entity.Weekday;
import com.seoulaim.domain.place.repository.ArtistPlaceRepository;
import com.seoulaim.domain.place.repository.KeywordRepository;
import com.seoulaim.domain.place.repository.PlaceEventRepository;
import com.seoulaim.domain.place.repository.PlaceKeywordRepository;
import com.seoulaim.domain.place.repository.PlaceOpeningHourRepository;
import com.seoulaim.domain.place.repository.PlaceRepository;
import com.seoulaim.domain.plan.dto.CreatePlanRequest;
import com.seoulaim.domain.plan.dto.PlanDetailResponse;
import com.seoulaim.domain.plan.dto.PlanDetailResponse.PlanArtistTag;
import com.seoulaim.domain.plan.dto.PlanDetailResponse.PlanBiasResponse;
import com.seoulaim.domain.plan.dto.PlanDetailResponse.PlanDayResponse;
import com.seoulaim.domain.plan.dto.PlanDetailResponse.PlanItemResponse;
import com.seoulaim.domain.plan.dto.PlanDetailResponse.PlanPlaceResponse;
import com.seoulaim.domain.plan.dto.PlanSummaryResponse;
import com.seoulaim.domain.plan.dto.RecommendDatesRequest;
import com.seoulaim.domain.plan.entity.PlanDay;
import com.seoulaim.domain.plan.entity.TravelPlan;
import com.seoulaim.domain.plan.repository.PlanArtistRepository;
import com.seoulaim.domain.plan.repository.PlanDayRepository;
import com.seoulaim.domain.plan.repository.PlanItemRepository;
import com.seoulaim.domain.plan.repository.TravelPlanRepository;
import com.seoulaim.domain.plan.service.PlanService;
import com.seoulaim.domain.user.entity.User;
import com.seoulaim.domain.user.repository.UserRepository;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Tag("integration")
@SpringBootTest
@Testcontainers
class PlanIntegrationTest {

  @Container @ServiceConnection
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(
          DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

  private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
  // KST 2026-10-29 12:00
  private static final Instant NOW = Instant.parse("2026-10-29T03:00:00Z");

  @MockitoBean private Clock clock;

  @Autowired private PlanService planService;
  @Autowired private PlanItemRepository planItemRepository;
  @Autowired private PlanDayRepository planDayRepository;
  @Autowired private TravelPlanRepository travelPlanRepository;
  @Autowired private PlanArtistRepository planArtistRepository;
  @Autowired private ArtistPlaceRepository artistPlaceRepository;
  @Autowired private PlaceKeywordRepository placeKeywordRepository;
  @Autowired private KeywordRepository keywordRepository;
  @Autowired private PlaceEventRepository placeEventRepository;
  @Autowired private PlaceOpeningHourRepository placeOpeningHourRepository;
  @Autowired private PlaceRepository placeRepository;
  @Autowired private ArtistRepository artistRepository;
  @Autowired private ArtistGroupRepository artistGroupRepository;
  @Autowired private UserRepository userRepository;

  private UUID userId;
  private UUID sanId;
  private UUID ateezId;
  private Place cafe;

  @BeforeEach
  void setUp() {
    planItemRepository.deleteAllInBatch();
    planDayRepository.deleteAllInBatch();
    planArtistRepository.deleteAllInBatch();
    travelPlanRepository.deleteAllInBatch();
    artistPlaceRepository.deleteAllInBatch();
    placeKeywordRepository.deleteAllInBatch();
    keywordRepository.deleteAllInBatch();
    placeEventRepository.deleteAllInBatch();
    placeOpeningHourRepository.deleteAllInBatch();
    placeRepository.deleteAllInBatch();
    artistRepository.deleteAllInBatch();
    artistGroupRepository.deleteAllInBatch();
    userRepository.deleteAllInBatch();

    given(clock.instant()).willReturn(NOW);

    userId = userRepository.save(User.createWithEmail("luna@example.com", "hash", "Luna")).getId();
    ArtistGroup ateez =
        artistGroupRepository.save(
            ArtistGroup.create("ATEEZ", "에이티즈", "エイティーズ", null, null, null, 1));
    Artist san = artistRepository.save(Artist.create(ateez, "SAN", "산", "サン", "山", null, null, 1));
    sanId = san.getId();
    ateezId = ateez.getId();

    cafe =
        placeRepository.save(
            Place.create(
                "어니언 성수",
                PlaceCategory.FANDOM_PLACE,
                "서울 성동구 아차산로9길 8",
                GEOMETRY.createPoint(new Coordinate(127.0581, 37.5447)),
                "성동구",
                null,
                null));
    Place birthdayCafe =
        placeRepository.save(
            Place.create(
                "테스트 생일카페",
                PlaceCategory.FANDOM_PLACE,
                "서울 마포구 테스트로 1",
                GEOMETRY.createPoint(new Coordinate(126.9236, 37.5563)),
                "마포구",
                null,
                null));
    saveDailyHours(cafe, LocalTime.of(10, 0), LocalTime.of(22, 0));
    saveDailyHours(birthdayCafe, LocalTime.of(10, 0), LocalTime.of(21, 0));
    artistPlaceRepository.save(ArtistPlace.ofGroup(cafe, ateez, "그룹 연결"));
    artistPlaceRepository.save(ArtistPlace.ofArtist(birthdayCafe, san, "멤버 연결"));
    placeEventRepository.save(
        PlaceEvent.create(
            birthdayCafe,
            "생일 이벤트",
            LocalDate.of(2026, 10, 30),
            LocalDate.of(2026, 11, 1),
            LocalTime.of(11, 0),
            LocalTime.of(20, 0)));
  }

  @Test
  @DisplayName("일정을 생성하면 점수 순으로 첫 장소를 정하고, 여는 시각까지 기다린 도착 시각을 저장한다")
  void createPlan_정상_순서와도착시각() {
    PlanDetailResponse result =
        planService.createPlan(
            userId,
            new CreatePlanRequest(
                LocalDate.of(2026, 10, 30),
                LocalDate.of(2026, 11, 3),
                List.of(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 10, 31)),
                List.of(sanId),
                null));

    assertThat(result.title()).isEqualTo("Luna's Travel");
    assertThat(result.days())
        .extracting(PlanDayResponse::visitDate)
        .containsExactly(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 2));

    List<PlanItemResponse> firstDay = result.days().getFirst().items();
    assertThat(firstDay)
        .extracting(item -> item.place().name())
        .containsExactly("테스트 생일카페", "어니언 성수");
    assertThat(firstDay.getFirst().arrivalTime()).isEqualTo(LocalTime.of(11, 0));
    // 이미 배정한 장소 제외 + 생일카페 이벤트 종료 → 둘째 날은 빈 목록
    assertThat(result.days().get(1).items()).isEmpty();
  }

  @Test
  @DisplayName("운영 기간이 있는 장소는 기간 밖의 날에 후보에서 제외한다")
  void createPlan_이벤트없는날_생일카페제외() {
    PlanDetailResponse result =
        planService.createPlan(
            userId,
            new CreatePlanRequest(
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 3),
                List.of(LocalDate.of(2026, 11, 2)),
                List.of(sanId),
                null));

    List<PlanItemResponse> items = result.days().getFirst().items();
    assertThat(items).extracting(item -> item.place().name()).containsExactly("어니언 성수");
    assertThat(items.getFirst().arrivalTime()).isEqualTo(LocalTime.of(10, 0));
  }

  @Test
  @DisplayName("방문일이 휴무 요일인 장소는 후보에서 제외한다")
  void createPlan_휴무요일_제외() {
    // 11/02 은 월요일
    placeOpeningHourRepository.deleteAllInBatch();
    for (Weekday day : Weekday.values()) {
      placeOpeningHourRepository.save(
          day == Weekday.MON
              ? PlaceOpeningHour.closedOn(cafe, day)
              : PlaceOpeningHour.open(
                  cafe, day, LocalTime.of(10, 0), LocalTime.of(22, 0), null, null));
    }

    assertThatThrownBy(
            () ->
                planService.createPlan(
                    userId,
                    new CreatePlanRequest(
                        LocalDate.of(2026, 11, 2),
                        LocalDate.of(2026, 11, 3),
                        List.of(LocalDate.of(2026, 11, 2)),
                        List.of(sanId),
                        null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_NO_CANDIDATE_PLACE);
  }

  @Test
  @DisplayName("브레이크 중 도착하면 브레이크가 끝날 때까지 기다린 시각을 저장한다")
  void createPlan_브레이크_대기() {
    placeOpeningHourRepository.deleteAllInBatch();
    for (Weekday day : Weekday.values()) {
      placeOpeningHourRepository.save(
          PlaceOpeningHour.open(
              cafe,
              day,
              LocalTime.of(9, 0),
              LocalTime.of(22, 0),
              LocalTime.of(10, 0),
              LocalTime.of(11, 0)));
    }

    PlanDetailResponse result =
        planService.createPlan(
            userId,
            new CreatePlanRequest(
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 3),
                List.of(LocalDate.of(2026, 11, 2)),
                List.of(sanId),
                null));

    assertThat(result.days().getFirst().items().getFirst().arrivalTime())
        .isEqualTo(LocalTime.of(11, 0));
  }

  @Test
  @DisplayName("숨김 장소는 후보에서 제외한다")
  void createPlan_숨김장소_제외() {
    cafe.changeVisibility(false);
    placeRepository.save(cafe);

    assertThatThrownBy(
            () ->
                planService.createPlan(
                    userId,
                    new CreatePlanRequest(
                        LocalDate.of(2026, 11, 2),
                        LocalDate.of(2026, 11, 3),
                        List.of(LocalDate.of(2026, 11, 2)),
                        List.of(sanId),
                        null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_NO_CANDIDATE_PLACE);
  }

  @Test
  @DisplayName("시작일이 오늘(KST) 이전이면 PLAN_INVALID_PERIOD 예외가 발생한다")
  void createPlan_과거날짜_예외() {
    assertThatThrownBy(
            () ->
                planService.createPlan(
                    userId,
                    new CreatePlanRequest(
                        LocalDate.of(2026, 10, 28),
                        LocalDate.of(2026, 10, 30),
                        List.of(LocalDate.of(2026, 10, 30)),
                        List.of(sanId),
                        null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_INVALID_PERIOD);
  }

  @Test
  @DisplayName("방문일이 여행 기간 밖이면 PLAN_VISIT_DATE_OUT_OF_PERIOD 예외가 발생한다")
  void createPlan_기간밖방문일_예외() {
    assertThatThrownBy(
            () ->
                planService.createPlan(
                    userId,
                    new CreatePlanRequest(
                        LocalDate.of(2026, 10, 30),
                        LocalDate.of(2026, 11, 3),
                        List.of(LocalDate.of(2026, 11, 5)),
                        List.of(sanId),
                        null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_VISIT_DATE_OUT_OF_PERIOD);
  }

  @Test
  @DisplayName("다른 사용자의 일정을 조회하면 없는 일정과 같은 PLAN_NOT_FOUND 예외가 발생한다")
  void getPlanDetail_다른사용자_예외() {
    UUID planId = createSamplePlan();
    UUID otherUserId =
        userRepository.save(User.createWithEmail("other@example.com", "hash", "Other")).getId();

    assertThatThrownBy(() -> planService.getPlanDetail(otherUserId, planId))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
  }

  @Test
  @DisplayName("일정을 삭제하면 하위 날짜·장소까지 삭제되고 다시 조회할 수 없다")
  void deletePlan_하위데이터삭제() {
    UUID planId = createSamplePlan();

    planService.deletePlan(userId, planId);

    assertThat(planItemRepository.count()).isZero();
    assertThat(planDayRepository.count()).isZero();
    assertThatThrownBy(() -> planService.getPlanDetail(userId, planId))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
  }

  @Test
  @DisplayName("일정 목록은 최신 생성순이고 nextCursor 로 다음 페이지를 이어서 조회한다")
  void findPlans_최신순_커서페이징() {
    // 제한 도입 전 데이터처럼 2개 보유한 상태
    User user = userRepository.findById(userId).orElseThrow();
    TravelPlan legacy =
        travelPlanRepository.save(
            TravelPlan.create(user, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3)));
    planDayRepository.save(PlanDay.create(legacy, 1, LocalDate.of(2026, 11, 2)));
    UUID older = legacy.getId();
    UUID newer = createSamplePlanIgnoringLimit();

    CursorPageResponse<PlanSummaryResponse> first = planService.findPlans(userId, null, 1);
    CursorPageResponse<PlanSummaryResponse> second =
        planService.findPlans(userId, first.nextCursor(), 1);

    assertThat(first.items()).extracting(PlanSummaryResponse::id).containsExactly(newer);
    assertThat(first.items().getFirst().dayCount()).isEqualTo(1);
    assertThat(first.nextCursor()).isNotNull();
    assertThat(second.items()).extracting(PlanSummaryResponse::id).containsExactly(older);
    assertThat(second.nextCursor()).isNull();
  }

  @Test
  @DisplayName("날짜 추천은 bias 관련 이벤트가 열리는 날을 우선하고, 동점이면 빠른 날을 고른다")
  void recommendDates_이벤트많은날우선() {
    List<LocalDate> dates =
        planService
            .recommendDates(
                userId,
                new RecommendDatesRequest(
                    LocalDate.of(2026, 10, 29), LocalDate.of(2026, 11, 3), 2, List.of(sanId)))
            .dates();

    assertThat(dates).containsExactly(LocalDate.of(2026, 10, 30), LocalDate.of(2026, 10, 31));
  }

  @Test
  @DisplayName("일정 상세에 생성 때 고른 bias 와 장소 태그의 그룹·멤버 id 가 포함된다")
  void getPlanDetail_bias와태그id() {
    UUID planId = createSamplePlan();

    PlanDetailResponse detail = planService.getPlanDetail(userId, planId);

    assertThat(detail.biases())
        .extracting(PlanBiasResponse::artistId, PlanBiasResponse::artistGroupId)
        .containsExactly(tuple(sanId, ateezId));
    PlanArtistTag tag = detail.days().getFirst().items().getFirst().place().artists().getFirst();
    assertThat(tag.artistGroupId()).isEqualTo(ateezId);
    // 어니언은 그룹 단위 연결
    assertThat(tag.artistId()).isNull();
    // 언어별 소개 문구가 없으면 기존 description 으로 대체
    assertThat(tag.description()).isEqualTo("그룹 연결");
    assertThat(tag.descriptions()).isEqualTo(new LocalizedText("그룹 연결", "그룹 연결", "그룹 연결", "그룹 연결"));
  }

  @Test
  @DisplayName("일정 장소에 언어별 주소·네이버 지도 링크·키워드 code(노출 순서)가 포함된다")
  void getPlanDetail_장소_addresses와keywordCodes() {
    cafe.update(
        new LocalizedText("Onion Seongsu", "어니언 성수", null, null),
        new LocalizedText(null, null, null, null),
        PlaceCategory.FANDOM_PLACE,
        true,
        new LocalizedText("8 Achasan-ro 9-gil", "서울 성동구 아차산로9길 8", null, null),
        cafe.getLocation(),
        "성동구",
        60,
        null,
        null,
        "https://naver.me/onion",
        List.of());
    placeRepository.save(cafe);
    Keyword goodsShop = keywordRepository.save(Keyword.create("GOODS_SHOP", 2));
    Keyword photoSpot = keywordRepository.save(Keyword.create("PHOTO_SPOT", 1));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, goodsShop));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, photoSpot));
    UUID planId = createSamplePlan();

    PlanDetailResponse detail = planService.getPlanDetail(userId, planId);

    PlanPlaceResponse place = detail.days().getFirst().items().getFirst().place();
    assertThat(place.id()).isEqualTo(cafe.getId());
    assertThat(place.address()).isEqualTo("서울 성동구 아차산로9길 8");
    assertThat(place.addresses())
        .isEqualTo(new LocalizedText("8 Achasan-ro 9-gil", "서울 성동구 아차산로9길 8", null, null));
    assertThat(place.naverMapUrl()).isEqualTo("https://naver.me/onion");
    assertThat(place.keywordCodes()).containsExactly("PHOTO_SPOT", "GOODS_SHOP");
  }

  @Test
  @DisplayName("일정 bias·장소 태그에 멤버·그룹 이름이 4개 언어로 포함되고 기존 영어 이름도 유지된다")
  void getPlanDetail_다국어이름() {
    UUID planId = createSamplePlan();

    PlanDetailResponse detail = planService.getPlanDetail(userId, planId);

    PlanBiasResponse bias = detail.biases().getFirst();
    assertThat(bias.artistNameEn()).isEqualTo("SAN");
    assertThat(bias.artistNames()).isEqualTo(new LocalizedText("SAN", "산", "サン", "山"));
    assertThat(bias.artistGroupNames())
        .isEqualTo(new LocalizedText("ATEEZ", "에이티즈", "エイティーズ", null));
    // 어니언은 그룹 단위 연결 → artistNames null
    PlanArtistTag tag = detail.days().getFirst().items().getFirst().place().artists().getFirst();
    assertThat(tag.artistGroupNameEn()).isEqualTo("ATEEZ");
    assertThat(tag.artistGroupNames().ja()).isEqualTo("エイティーズ");
    assertThat(tag.artistNames()).isNull();
    // 키워드 없는 장소는 빈 배열
    assertThat(detail.days().getFirst().items().getFirst().place().keywordCodes()).isEmpty();
  }

  @Test
  @DisplayName("일정이 이미 있으면 새로 만들 수 없고 PLAN_EXISTS 예외가 발생한다")
  void createPlan_이미있음_예외() {
    createSamplePlan();

    assertThatThrownBy(this::createSamplePlan)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLAN_EXISTS);
    assertThat(travelPlanRepository.countByUserId(userId)).isEqualTo(1);
  }

  @Test
  @DisplayName("일정을 삭제하면 다시 만들 수 있다")
  void createPlan_삭제후재생성() {
    UUID planId = createSamplePlan();
    planService.deletePlan(userId, planId);

    UUID recreated = createSamplePlan();

    assertThat(recreated).isNotEqualTo(planId);
    assertThat(planArtistRepository.count()).isEqualTo(1);
  }

  // 목록 테스트용: 기존 일정이 있어도 서비스 제한 없이 새 일정을 직접 생성
  private UUID createSamplePlanIgnoringLimit() {
    User user = userRepository.findById(userId).orElseThrow();
    TravelPlan plan =
        travelPlanRepository.save(
            TravelPlan.create(user, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3)));
    planDayRepository.save(PlanDay.create(plan, 1, LocalDate.of(2026, 11, 2)));
    return plan.getId();
  }

  // 11/02 하루, 어니언 1곳짜리 일정
  private UUID createSamplePlan() {
    return planService
        .createPlan(
            userId,
            new CreatePlanRequest(
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 3),
                List.of(LocalDate.of(2026, 11, 2)),
                List.of(sanId),
                null))
        .id();
  }

  private void saveDailyHours(Place place, LocalTime opensAt, LocalTime closesAt) {
    for (Weekday day : Weekday.values()) {
      placeOpeningHourRepository.save(
          PlaceOpeningHour.open(place, day, opensAt, closesAt, null, null));
    }
  }
}
