package com.seoulaim.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.artist.repository.ArtistGroupRepository;
import com.seoulaim.domain.artist.repository.ArtistRepository;
import com.seoulaim.domain.place.dto.FavoritePlaceResponse;
import com.seoulaim.domain.place.dto.PlaceDetailResponse;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.ArtistLink;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.OperatingPeriod;
import com.seoulaim.domain.place.dto.PlacePeriodStatus;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.Keyword;
import com.seoulaim.domain.place.entity.LocalizedText;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.entity.PlaceEvent;
import com.seoulaim.domain.place.entity.PlaceImage;
import com.seoulaim.domain.place.entity.PlaceKeyword;
import com.seoulaim.domain.place.entity.PlaceOpeningHour;
import com.seoulaim.domain.place.entity.Weekday;
import com.seoulaim.domain.place.repository.ArtistPlaceRepository;
import com.seoulaim.domain.place.repository.KeywordRepository;
import com.seoulaim.domain.place.repository.PlaceEventRepository;
import com.seoulaim.domain.place.repository.PlaceFavoriteRepository;
import com.seoulaim.domain.place.repository.PlaceImageRepository;
import com.seoulaim.domain.place.repository.PlaceKeywordRepository;
import com.seoulaim.domain.place.repository.PlaceOpeningHourRepository;
import com.seoulaim.domain.place.repository.PlaceRepository;
import com.seoulaim.domain.place.service.PlaceFavoriteService;
import com.seoulaim.domain.place.service.PlaceService;
import com.seoulaim.domain.user.entity.User;
import com.seoulaim.domain.user.repository.UserRepository;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Tag("integration")
@SpringBootTest
@Testcontainers
class PlaceIntegrationTest {

  @Container @ServiceConnection
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(
          DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

  private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
  // KST 2026-10-29 (목) 12:00
  private static final Instant NOON_KST = Instant.parse("2026-10-29T03:00:00Z");

  @MockitoBean private Clock clock;

  @Autowired private PlaceService placeService;
  @Autowired private PlaceFavoriteService placeFavoriteService;
  @Autowired private PlaceRepository placeRepository;
  @Autowired private PlaceImageRepository placeImageRepository;
  @Autowired private PlaceEventRepository placeEventRepository;
  @Autowired private PlaceOpeningHourRepository placeOpeningHourRepository;
  @Autowired private ArtistPlaceRepository artistPlaceRepository;
  @Autowired private PlaceFavoriteRepository placeFavoriteRepository;
  @Autowired private PlaceKeywordRepository placeKeywordRepository;
  @Autowired private KeywordRepository keywordRepository;
  @Autowired private ArtistRepository artistRepository;
  @Autowired private ArtistGroupRepository artistGroupRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  private UUID userId;
  private Place cafe;
  private ArtistGroup ive;

  @BeforeEach
  void setUp() {
    placeFavoriteRepository.deleteAllInBatch();
    placeKeywordRepository.deleteAllInBatch();
    keywordRepository.deleteAllInBatch();
    artistPlaceRepository.deleteAllInBatch();
    placeEventRepository.deleteAllInBatch();
    placeOpeningHourRepository.deleteAllInBatch();
    placeImageRepository.deleteAllInBatch();
    placeRepository.deleteAllInBatch();
    artistRepository.deleteAllInBatch();
    artistGroupRepository.deleteAllInBatch();
    userRepository.deleteAllInBatch();

    given(clock.instant()).willReturn(NOON_KST);

    userId = userRepository.save(User.createWithEmail("luna@example.com", "hash", "Luna")).getId();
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
    saveDailyHours(cafe, LocalTime.of(10, 0), LocalTime.of(22, 0), null, null);
    placeImageRepository.save(PlaceImage.create(cafe, "place/b.jpg", 2));
    placeImageRepository.save(PlaceImage.create(cafe, "place/a.jpg", 1));

    ive = artistGroupRepository.save(ArtistGroup.create("IVE", "아이브", "アイヴ", "艾薇", null, null, 1));
    Artist liz = artistRepository.save(Artist.create(ive, "LIZ", "리즈", "リズ", null, null, null, 1));
    artistPlaceRepository.save(ArtistPlace.ofArtist(cafe, liz, "멤버 연결"));
  }

  @Test
  @DisplayName("장소 상세는 위치·이미지 순서·아티스트 연결·영업 여부를 함께 반환한다")
  void getPlaceDetail_정상조회() {
    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.location().latitude()).isEqualTo(37.5447);
    assertThat(result.location().longitude()).isEqualTo(127.0581);
    assertThat(result.imageKeys()).containsExactly("place/a.jpg", "place/b.jpg");
    assertThat(result.artists()).hasSize(1);
    assertThat(result.artists().getFirst().artistNameEn()).isEqualTo("LIZ");
    assertThat(result.artists().getFirst().artistGroupNameEn()).isEqualTo("IVE");
    assertThat(result.opensAt()).isEqualTo(LocalTime.of(10, 0));
    assertThat(result.closesAt()).isEqualTo(LocalTime.of(22, 0));
    assertThat(result.isOpenNow()).isTrue();
    assertThat(result.openingHours()).hasSize(7);
    assertThat(result.openingHours().getFirst().dayOfWeek()).isEqualTo(Weekday.MON);
    assertThat(result.ongoingEvent()).isNull();
    assertThat(result.isFavorite()).isFalse();
    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.ALWAYS);
    assertThat(result.operatingPeriods()).isEmpty();
    assertThat(result.keywordCodes()).isEmpty();
  }

  @Test
  @DisplayName("오늘 진행 중인 운영 기간이 있으면 ONGOING 이고 상시 영업시간으로 영업 여부를 계산한다")
  void getPlaceDetail_기간진행중_ONGOING() {
    saveEvent("팝업", LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 31));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.ONGOING);
    assertThat(result.isOpenNow()).isTrue();
    assertThat(result.ongoingEvent().title()).isEqualTo("팝업");
  }

  @Test
  @DisplayName("운영 기간이 오늘 끝나면 ONGOING 이다 (종료일 당일 포함)")
  void getPlaceDetail_종료일당일_ONGOING() {
    saveEvent("팝업", LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 29));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.ONGOING);
    assertThat(result.isOpenNow()).isTrue();
  }

  @Test
  @DisplayName("운영 기간이 시작 전이면 UPCOMING 이고, 영업시간 안이어도 isOpenNow 는 false (오늘 영업시간은 유지)")
  void getPlaceDetail_기간시작전_UPCOMING() {
    saveEvent("생일 카페", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.UPCOMING);
    assertThat(result.isOpenNow()).isFalse();
    assertThat(result.opensAt()).isEqualTo(LocalTime.of(10, 0));
    assertThat(result.closesAt()).isEqualTo(LocalTime.of(22, 0));
    assertThat(result.ongoingEvent()).isNull();
  }

  @Test
  @DisplayName("운영 기간이 모두 끝났으면 ENDED 이고 isOpenNow 는 false")
  void getPlaceDetail_기간종료_ENDED() {
    saveEvent("지난 팝업", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.ENDED);
    assertThat(result.isOpenNow()).isFalse();
    assertThat(result.opensAt()).isEqualTo(LocalTime.of(10, 0));
  }

  @Test
  @DisplayName("영업시간 없는 장소도 기간 밖이면 isOpenNow 는 false")
  void getPlaceDetail_영업시간없음_기간밖() {
    placeOpeningHourRepository.deleteAllInBatch();
    saveEvent("지난 팝업", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.isOpenNow()).isFalse();
    assertThat(result.opensAt()).isNull();
  }

  @Test
  @DisplayName("operatingPeriods 는 끝난 기간·시작 전 기간 모두 시작일순으로 반환하고, 남은 기간이 있으면 UPCOMING")
  void getPlaceDetail_운영기간목록_시작일순() {
    placeEventRepository.save(
        PlaceEvent.create(
            cafe,
            "다음 팝업",
            LocalDate.of(2026, 11, 5),
            LocalDate.of(2026, 11, 10),
            LocalTime.of(11, 0),
            LocalTime.of(19, 0)));
    saveEvent("지난 팝업", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.periodStatus()).isEqualTo(PlacePeriodStatus.UPCOMING);
    assertThat(result.operatingPeriods())
        .extracting(OperatingPeriod::title, OperatingPeriod::startsOn, OperatingPeriod::opensAt)
        .containsExactly(
            tuple("지난 팝업", LocalDate.of(2026, 10, 1), null),
            tuple("다음 팝업", LocalDate.of(2026, 11, 5), LocalTime.of(11, 0)));
  }

  @Test
  @DisplayName("장소 상세의 keywordCodes 는 키워드 노출 순서로 반환한다")
  void getPlaceDetail_keywordCodes_노출순서() {
    Keyword photoSpot = keywordRepository.save(Keyword.create("PHOTO_SPOT", 2));
    Keyword cafeKeyword = keywordRepository.save(Keyword.create("CAFE", 1));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, photoSpot));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, cafeKeyword));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.keywordCodes()).containsExactly("CAFE", "PHOTO_SPOT");
  }

  @Test
  @DisplayName("아티스트 연결에 멤버·그룹 이름이 4개 언어로 포함되고, 그룹 단위 연결은 artistNames 가 null")
  void getPlaceDetail_다국어이름() {
    artistPlaceRepository.save(ArtistPlace.ofGroup(cafe, ive, "그룹 연결"));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    ArtistLink memberLink = result.artists().get(0);
    assertThat(memberLink.artistNameEn()).isEqualTo("LIZ");
    assertThat(memberLink.artistNames()).isEqualTo(new LocalizedText("LIZ", "리즈", "リズ", null));
    assertThat(memberLink.artistGroupNames())
        .isEqualTo(new LocalizedText("IVE", "아이브", "アイヴ", "艾薇"));
    ArtistLink groupLink = result.artists().get(1);
    assertThat(groupLink.artistId()).isNull();
    assertThat(groupLink.artistNames()).isNull();
    assertThat(groupLink.artistGroupNames().ko()).isEqualTo("아이브");
  }

  @Test
  @DisplayName("소개 문구는 언어별 값이 있으면 그 값, 없는 언어는 기존 description 으로 채우고 description 문자열은 유지한다")
  void getPlaceDetail_소개문구다국어_대체() {
    artistPlaceRepository.save(
        ArtistPlace.ofGroup(
            cafe, ive, "그룹 연결", new LocalizedText("Group spot", null, "グループ", null)));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    ArtistLink memberLink = result.artists().get(0);
    assertThat(memberLink.description()).isEqualTo("멤버 연결");
    assertThat(memberLink.descriptions())
        .isEqualTo(new LocalizedText("멤버 연결", "멤버 연결", "멤버 연결", "멤버 연결"));
    ArtistLink groupLink = result.artists().get(1);
    assertThat(groupLink.description()).isEqualTo("그룹 연결");
    assertThat(groupLink.descriptions())
        .isEqualTo(new LocalizedText("Group spot", "그룹 연결", "グループ", "그룹 연결"));
  }

  @Test
  @DisplayName("진행 중 이벤트에 운영시간이 있으면 이벤트 시간 기준으로 영업 여부를 계산한다")
  void getPlaceDetail_진행중이벤트_이벤트시간우선() {
    placeEventRepository.save(
        PlaceEvent.create(
            cafe,
            "생일 카페",
            LocalDate.of(2026, 10, 25),
            LocalDate.of(2026, 10, 31),
            LocalTime.of(14, 0),
            LocalTime.of(20, 0)));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.ongoingEvent().title()).isEqualTo("생일 카페");
    assertThat(result.opensAt()).isEqualTo(LocalTime.of(14, 0));
    assertThat(result.isOpenNow()).isFalse();
  }

  @Test
  @DisplayName("오늘이 휴무 요일이면 오늘 영업시간은 null 이고 영업 중이 아니다")
  void getPlaceDetail_휴무요일() {
    placeOpeningHourRepository.deleteAllInBatch();
    for (Weekday day : Weekday.values()) {
      placeOpeningHourRepository.save(
          day == Weekday.THU
              ? PlaceOpeningHour.closedOn(cafe, day)
              : PlaceOpeningHour.open(
                  cafe, day, LocalTime.of(10, 0), LocalTime.of(22, 0), null, null));
    }

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.opensAt()).isNull();
    assertThat(result.closesAt()).isNull();
    assertThat(result.isOpenNow()).isFalse();
  }

  @Test
  @DisplayName("브레이크 시간에는 영업 중이 아니다")
  void getPlaceDetail_브레이크() {
    placeOpeningHourRepository.deleteAllInBatch();
    saveDailyHours(
        cafe, LocalTime.of(10, 0), LocalTime.of(22, 0), LocalTime.of(11, 30), LocalTime.of(12, 30));

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.isOpenNow()).isFalse();
    assertThat(result.openingHours().getFirst().breakStartsAt()).isEqualTo(LocalTime.of(11, 30));
  }

  @Test
  @DisplayName("영업시간이 없는 장소는 언제든 영업 중이고 openingHours 는 null 이다")
  void getPlaceDetail_영업시간없음() {
    placeOpeningHourRepository.deleteAllInBatch();

    PlaceDetailResponse result = placeService.getPlaceDetail(userId, cafe.getId());

    assertThat(result.opensAt()).isNull();
    assertThat(result.isOpenNow()).isTrue();
    assertThat(result.openingHours()).isNull();
  }

  @Test
  @DisplayName("숨김 장소는 상세 조회·즐겨찾기 시 PLACE_NOT_FOUND 예외가 발생한다")
  void getPlaceDetail_숨김장소_예외() {
    cafe.changeVisibility(false);
    placeRepository.save(cafe);

    assertThatThrownBy(() -> placeService.getPlaceDetail(userId, cafe.getId()))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_NOT_FOUND);
    assertThatThrownBy(() -> placeFavoriteService.addFavorite(userId, cafe.getId()))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_NOT_FOUND);
  }

  @Test
  @DisplayName("존재하지 않는 장소면 PLACE_NOT_FOUND 예외가 발생한다")
  void getPlaceDetail_없는장소_예외() {
    assertThatThrownBy(() -> placeService.getPlaceDetail(userId, UUID.randomUUID()))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_NOT_FOUND);
  }

  @Test
  @DisplayName("즐겨찾기를 두 번 등록해도 한 건만 저장되고, 두 번 해제해도 예외가 없다")
  void favorite_반복호출_결과동일() {
    placeFavoriteService.addFavorite(userId, cafe.getId());
    placeFavoriteService.addFavorite(userId, cafe.getId());

    assertThat(placeFavoriteRepository.count()).isEqualTo(1);
    assertThat(placeService.getPlaceDetail(userId, cafe.getId()).isFavorite()).isTrue();

    placeFavoriteService.removeFavorite(userId, cafe.getId());
    placeFavoriteService.removeFavorite(userId, cafe.getId());

    assertThat(placeFavoriteRepository.count()).isZero();
  }

  @Test
  @DisplayName("존재하지 않는 장소를 즐겨찾기하면 PLACE_NOT_FOUND 예외가 발생한다")
  void addFavorite_없는장소_예외() {
    assertThatThrownBy(() -> placeFavoriteService.addFavorite(userId, UUID.randomUUID()))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_NOT_FOUND);
  }

  @Test
  @DisplayName("즐겨찾기 목록은 최근 등록순이고, 등록 시각이 같으면 id 내림차순이며 대표 이미지·위치·등록 시각을 포함한다")
  void findFavoritePlaces_최근등록순() {
    Place second = savePlace("두 번째");
    Place third = savePlace("세 번째");
    UUID cafeFavorite = favorite(cafe, "2026-10-01T00:00:00Z");
    favorite(second, "2026-10-03T00:00:00Z");
    UUID thirdFavorite = favorite(third, "2026-10-01T00:00:00Z");

    CursorPageResponse<FavoritePlaceResponse> result =
        placeFavoriteService.findFavoritePlaces(userId, null, 50);

    // 같은 시각(10/01)인 둘은 즐겨찾기 id 가 큰 쪽이 먼저 (PostgreSQL uuid 순서 = 16진 문자열 순서)
    UUID tieFirst =
        cafeFavorite.toString().compareTo(thirdFavorite.toString()) > 0
            ? cafe.getId()
            : third.getId();
    UUID tieSecond = tieFirst.equals(cafe.getId()) ? third.getId() : cafe.getId();
    assertThat(result.items())
        .extracting(FavoritePlaceResponse::id)
        .containsExactly(second.getId(), tieFirst, tieSecond);
    assertThat(result.nextCursor()).isNull();
    FavoritePlaceResponse cafeItem =
        result.items().stream().filter(i -> i.id().equals(cafe.getId())).findFirst().orElseThrow();
    assertThat(cafeItem.name()).isEqualTo("어니언 성수");
    assertThat(cafeItem.names().ko()).isEqualTo("어니언 성수");
    assertThat(cafeItem.address()).isEqualTo("서울 성동구 아차산로9길 8");
    assertThat(cafeItem.addresses().ko()).isEqualTo("서울 성동구 아차산로9길 8");
    assertThat(cafeItem.thumbnailImageKey()).isEqualTo("place/a.jpg");
    assertThat(cafeItem.location().latitude()).isEqualTo(37.5447);
    assertThat(cafeItem.favoritedAt()).isEqualTo(Instant.parse("2026-10-01T00:00:00Z"));
    FavoritePlaceResponse secondItem = result.items().getFirst();
    assertThat(secondItem.thumbnailImageKey()).isNull();
  }

  @Test
  @DisplayName("nextCursor 로 다음 페이지를 이어서 조회하면 빠짐·중복 없이 끝까지 조회된다")
  void findFavoritePlaces_커서로다음페이지() {
    // 장소 i 의 등록 시각 = 10월 i 일 → 최근 등록순은 장소 5 → 1
    for (int i = 1; i <= 5; i++) {
      favorite(savePlace("장소 " + i), "2026-10-0" + i + "T00:00:00Z");
    }

    CursorPageResponse<FavoritePlaceResponse> first =
        placeFavoriteService.findFavoritePlaces(userId, null, 2);
    CursorPageResponse<FavoritePlaceResponse> secondPage =
        placeFavoriteService.findFavoritePlaces(userId, first.nextCursor(), 2);
    CursorPageResponse<FavoritePlaceResponse> last =
        placeFavoriteService.findFavoritePlaces(userId, secondPage.nextCursor(), 2);

    List<String> names = new ArrayList<>();
    first.items().forEach(item -> names.add(item.name()));
    secondPage.items().forEach(item -> names.add(item.name()));
    last.items().forEach(item -> names.add(item.name()));
    assertThat(first.items()).hasSize(2);
    assertThat(first.nextCursor()).isNotNull();
    assertThat(secondPage.nextCursor()).isNotNull();
    assertThat(last.items()).hasSize(1);
    assertThat(last.nextCursor()).isNull();
    assertThat(names).containsExactly("장소 5", "장소 4", "장소 3", "장소 2", "장소 1");
  }

  @Test
  @DisplayName("즐겨찾기 목록에서 숨김 장소와 다른 회원의 즐겨찾기는 제외된다")
  void findFavoritePlaces_숨김장소_다른회원_제외() {
    Place hidden = savePlace("숨김 장소");
    favorite(cafe, "2026-10-01T00:00:00Z");
    favorite(hidden, "2026-10-02T00:00:00Z");
    hidden.changeVisibility(false);
    placeRepository.save(hidden);
    User other = userRepository.save(User.createWithEmail("other@example.com", "hash", "Other"));
    Place othersPlace = savePlace("다른 회원 장소");
    placeFavoriteService.addFavorite(other.getId(), othersPlace.getId());

    CursorPageResponse<FavoritePlaceResponse> result =
        placeFavoriteService.findFavoritePlaces(userId, null, 50);

    assertThat(result.items()).extracting(FavoritePlaceResponse::id).containsExactly(cafe.getId());
  }

  @Test
  @DisplayName("즐겨찾기가 없으면 빈 목록과 nextCursor null 을 반환한다")
  void findFavoritePlaces_없음_빈목록() {
    CursorPageResponse<FavoritePlaceResponse> result =
        placeFavoriteService.findFavoritePlaces(userId, null, 50);

    assertThat(result.items()).isEmpty();
    assertThat(result.nextCursor()).isNull();
  }

  @Test
  @DisplayName("잘못된 cursor 면 PLACE_INVALID_CURSOR 예외가 발생한다")
  void findFavoritePlaces_잘못된커서_예외() {
    assertThatThrownBy(() -> placeFavoriteService.findFavoritePlaces(userId, "not-a-cursor", 50))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_INVALID_CURSOR);
  }

  private Place savePlace(String name) {
    return placeRepository.save(
        Place.create(
            name,
            PlaceCategory.FANDOM_PLACE,
            "서울 마포구 테스트로 1",
            GEOMETRY.createPoint(new Coordinate(126.9236, 37.5563)),
            "마포구",
            null,
            null));
  }

  // 즐겨찾기 등록 후 등록 시각을 지정 (정렬 검증용)
  private UUID favorite(Place place, String createdAt) {
    placeFavoriteService.addFavorite(userId, place.getId());
    UUID favoriteId =
        jdbcTemplate.queryForObject(
            "SELECT id FROM place_favorites WHERE user_id = ? AND place_id = ?",
            UUID.class,
            userId,
            place.getId());
    jdbcTemplate.update(
        "UPDATE place_favorites SET created_at = ?::timestamptz WHERE id = ?",
        createdAt,
        favoriteId);
    return favoriteId;
  }

  private void saveEvent(String title, LocalDate startsOn, LocalDate endsOn) {
    placeEventRepository.save(PlaceEvent.create(cafe, title, startsOn, endsOn, null, null));
  }

  private void saveDailyHours(
      Place place,
      LocalTime opensAt,
      LocalTime closesAt,
      LocalTime breakStartsAt,
      LocalTime breakEndsAt) {
    for (Weekday day : Weekday.values()) {
      placeOpeningHourRepository.save(
          PlaceOpeningHour.open(place, day, opensAt, closesAt, breakStartsAt, breakEndsAt));
    }
  }
}
