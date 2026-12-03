package com.seoulaim.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.artist.repository.ArtistGroupRepository;
import com.seoulaim.domain.artist.repository.ArtistRepository;
import com.seoulaim.domain.place.dto.MapPlaceListRequest;
import com.seoulaim.domain.place.dto.MapPlaceResponse;
import com.seoulaim.domain.place.dto.PlaceLinkType;
import com.seoulaim.domain.place.dto.PlacePeriodStatus;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.Keyword;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceCategory;
import com.seoulaim.domain.place.entity.PlaceEvent;
import com.seoulaim.domain.place.entity.PlaceImage;
import com.seoulaim.domain.place.entity.PlaceKeyword;
import com.seoulaim.domain.place.repository.ArtistPlaceRepository;
import com.seoulaim.domain.place.repository.KeywordRepository;
import com.seoulaim.domain.place.repository.PlaceEventRepository;
import com.seoulaim.domain.place.repository.PlaceFavoriteRepository;
import com.seoulaim.domain.place.repository.PlaceImageRepository;
import com.seoulaim.domain.place.repository.PlaceKeywordRepository;
import com.seoulaim.domain.place.repository.PlaceOpeningHourRepository;
import com.seoulaim.domain.place.repository.PlaceRepository;
import com.seoulaim.domain.place.service.MapPlaceService;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
class MapPlaceIntegrationTest {

  @Container @ServiceConnection
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(
          DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

  private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
  // KST 2026-10-29 12:00
  private static final Instant NOON_KST = Instant.parse("2026-10-29T03:00:00Z");
  // 성수 (127.0581, 37.5447) / 마포 (126.9236, 37.5563)
  private static final double SEONGSU_LNG = 127.0581;
  private static final double SEONGSU_LAT = 37.5447;
  private static final double MAPO_LNG = 126.9236;
  private static final double MAPO_LAT = 37.5563;

  @MockitoBean private Clock clock;

  @Autowired private MapPlaceService mapPlaceService;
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

  private ArtistGroup ive;
  private Artist liz;
  private Artist wonyoung;
  private Artist san;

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

    given(clock.instant()).willReturn(NOON_KST);

    ive = artistGroupRepository.save(ArtistGroup.create("IVE", "아이브", null, null, null, null, 1));
    liz = artistRepository.save(Artist.create(ive, "LIZ", "리즈", null, null, null, null, 1));
    wonyoung =
        artistRepository.save(Artist.create(ive, "WONYOUNG", "원영", null, null, null, null, 2));
    ArtistGroup ateez =
        artistGroupRepository.save(ArtistGroup.create("ATEEZ", "에이티즈", null, null, null, null, 2));
    san = artistRepository.save(Artist.create(ateez, "SAN", "산", null, null, null, null, 1));
  }

  @Test
  @DisplayName("멤버로 조회하면 직접 연결 장소(ARTIST)와 그 그룹 단위 장소(GROUP)를 함께 반환한다")
  void findMapPlaces_멤버조회_직접연결과그룹단위() {
    Place lizCafe = savePlace("리즈 카페", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(lizCafe, liz, null));
    Place iveSpot = savePlace("아이브 촬영지", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofGroup(iveSpot, ive, null));

    List<MapPlaceResponse> items = mapPlaceService.findMapPlaces(byArtist(liz)).items();

    assertThat(items)
        .extracting(MapPlaceResponse::name, MapPlaceResponse::linkType)
        .containsExactlyInAnyOrder(
            tuple("리즈 카페", PlaceLinkType.ARTIST), tuple("아이브 촬영지", PlaceLinkType.GROUP));
  }

  @Test
  @DisplayName("멤버 직접 연결과 그룹 단위 연결이 모두 있는 장소는 ARTIST 로 한 번만 나온다")
  void findMapPlaces_둘다연결_ARTIST한번() {
    Place both = savePlace("둘 다 연결", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(both, liz, null));
    artistPlaceRepository.save(ArtistPlace.ofGroup(both, ive, null));
    artistPlaceRepository.save(ArtistPlace.ofArtist(both, wonyoung, null));

    List<MapPlaceResponse> items = mapPlaceService.findMapPlaces(byArtist(liz)).items();

    assertThat(items).hasSize(1);
    assertThat(items.getFirst().linkType()).isEqualTo(PlaceLinkType.ARTIST);
  }

  @Test
  @DisplayName("같은 그룹 다른 멤버의 장소와 다른 그룹 장소는 멤버 조회에 포함되지 않는다")
  void findMapPlaces_다른멤버장소_미포함() {
    Place wonyoungCafe = savePlace("원영 카페", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(wonyoungCafe, wonyoung, null));
    Place sanCafe = savePlace("산 카페", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(sanCafe, san, null));

    assertThat(mapPlaceService.findMapPlaces(byArtist(liz)).items()).isEmpty();
  }

  @Test
  @DisplayName("그룹으로 조회하면 그룹 단위 장소와 멤버 연결 장소 전체를 반환한다")
  void findMapPlaces_그룹조회_전체() {
    Place lizCafe = savePlace("리즈 카페", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(lizCafe, liz, null));
    Place wonyoungCafe = savePlace("원영 카페", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(wonyoungCafe, wonyoung, null));
    Place iveSpot = savePlace("아이브 촬영지", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofGroup(iveSpot, ive, null));
    Place sanCafe = savePlace("산 카페", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(sanCafe, san, null));

    List<MapPlaceResponse> items =
        mapPlaceService
            .findMapPlaces(new MapPlaceListRequest(null, ive.getId(), null, null, null, null))
            .items();

    assertThat(items)
        .extracting(MapPlaceResponse::name, MapPlaceResponse::linkType)
        .containsExactlyInAnyOrder(
            tuple("리즈 카페", PlaceLinkType.ARTIST),
            tuple("원영 카페", PlaceLinkType.ARTIST),
            tuple("아이브 촬영지", PlaceLinkType.GROUP));
  }

  @Test
  @DisplayName("숨김 장소는 제외된다")
  void findMapPlaces_숨김제외() {
    Place hidden = savePlace("숨김", SEONGSU_LNG, SEONGSU_LAT);
    hidden.changeVisibility(false);
    placeRepository.save(hidden);
    artistPlaceRepository.save(ArtistPlace.ofArtist(hidden, liz, null));

    assertThat(mapPlaceService.findMapPlaces(byArtist(liz)).items()).isEmpty();
  }

  @Test
  @DisplayName("운영 기간이 모두 끝난(ENDED) 장소는 제외하고 시작 전(UPCOMING)·진행 중·상시 장소는 포함한다")
  void findMapPlaces_ENDED제외_UPCOMING포함() {
    Place ended = savePlace("끝난 팝업", SEONGSU_LNG, SEONGSU_LAT);
    saveEvent(ended, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5));
    Place upcoming = savePlace("다음 생일카페", SEONGSU_LNG, SEONGSU_LAT);
    saveEvent(upcoming, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10));
    Place ongoing = savePlace("진행 중 팝업", SEONGSU_LNG, SEONGSU_LAT);
    saveEvent(ongoing, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5));
    saveEvent(ongoing, LocalDate.of(2026, 10, 29), LocalDate.of(2026, 10, 29));
    Place always = savePlace("상시", SEONGSU_LNG, SEONGSU_LAT);
    for (Place place : List.of(ended, upcoming, ongoing, always)) {
      artistPlaceRepository.save(ArtistPlace.ofArtist(place, liz, null));
    }

    List<MapPlaceResponse> items = mapPlaceService.findMapPlaces(byArtist(liz)).items();

    assertThat(items)
        .extracting(MapPlaceResponse::name, MapPlaceResponse::periodStatus)
        .containsExactlyInAnyOrder(
            tuple("다음 생일카페", PlacePeriodStatus.UPCOMING),
            tuple("진행 중 팝업", PlacePeriodStatus.ONGOING),
            tuple("상시", PlacePeriodStatus.ALWAYS));
  }

  @Test
  @DisplayName("bounds 4개가 모두 오면 사각형 안의 장소만 반환한다 (PostGIS)")
  void findMapPlaces_bounds안과밖() {
    Place seongsu = savePlace("성수", SEONGSU_LNG, SEONGSU_LAT);
    Place mapo = savePlace("마포", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(seongsu, liz, null));
    artistPlaceRepository.save(ArtistPlace.ofArtist(mapo, liz, null));

    List<MapPlaceResponse> aroundSeongsu =
        mapPlaceService
            .findMapPlaces(new MapPlaceListRequest(liz.getId(), null, 37.53, 127.04, 37.56, 127.07))
            .items();
    List<MapPlaceResponse> wholeSeoul =
        mapPlaceService
            .findMapPlaces(new MapPlaceListRequest(liz.getId(), null, 37.4, 126.7, 37.7, 127.2))
            .items();
    List<MapPlaceResponse> outside =
        mapPlaceService
            .findMapPlaces(new MapPlaceListRequest(liz.getId(), null, 35.0, 129.0, 35.2, 129.2))
            .items();

    assertThat(aroundSeongsu).extracting(MapPlaceResponse::name).containsExactly("성수");
    assertThat(wholeSeoul).extracting(MapPlaceResponse::name).containsExactlyInAnyOrder("성수", "마포");
    assertThat(outside).isEmpty();
  }

  @Test
  @DisplayName("항목에 위치·분류·키워드 code(노출 순서)·대표 이미지가 포함되고 nextCursor 는 null")
  void findMapPlaces_항목필드() {
    Place cafe = savePlace("리즈 카페", SEONGSU_LNG, SEONGSU_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(cafe, liz, null));
    Keyword photoSpot = keywordRepository.save(Keyword.create("PHOTO_SPOT", 2));
    Keyword cafeKeyword = keywordRepository.save(Keyword.create("CAFE", 1));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, photoSpot));
    placeKeywordRepository.save(PlaceKeyword.create(cafe, cafeKeyword));
    placeImageRepository.save(PlaceImage.create(cafe, "place/b.jpg", 2));
    placeImageRepository.save(PlaceImage.create(cafe, "place/a.jpg", 1));
    Place noImage = savePlace("이미지 없음", MAPO_LNG, MAPO_LAT);
    artistPlaceRepository.save(ArtistPlace.ofArtist(noImage, liz, null));

    var page = mapPlaceService.findMapPlaces(byArtist(liz));

    assertThat(page.nextCursor()).isNull();
    MapPlaceResponse item =
        page.items().stream().filter(i -> i.id().equals(cafe.getId())).findFirst().orElseThrow();
    assertThat(item.names().ko()).isEqualTo("리즈 카페");
    assertThat(item.location().latitude()).isEqualTo(SEONGSU_LAT);
    assertThat(item.location().longitude()).isEqualTo(SEONGSU_LNG);
    assertThat(item.category()).isEqualTo(PlaceCategory.FANDOM_PLACE);
    assertThat(item.keywordCodes()).containsExactly("CAFE", "PHOTO_SPOT");
    assertThat(item.thumbnailImageKey()).isEqualTo("place/a.jpg");
    MapPlaceResponse other =
        page.items().stream().filter(i -> i.id().equals(noImage.getId())).findFirst().orElseThrow();
    assertThat(other.thumbnailImageKey()).isNull();
    assertThat(other.keywordCodes()).isEmpty();
  }

  @Test
  @DisplayName(
      "없는 멤버는 ARTIST_NOT_FOUND, 없는 그룹은 ARTIST_GROUP_NOT_FOUND, 소속이 다르면 ARTIST_NOT_IN_GROUP")
  void findMapPlaces_대상오류() {
    assertThatThrownBy(
            () ->
                mapPlaceService.findMapPlaces(
                    new MapPlaceListRequest(UUID.randomUUID(), null, null, null, null, null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.ARTIST_NOT_FOUND);
    assertThatThrownBy(
            () ->
                mapPlaceService.findMapPlaces(
                    new MapPlaceListRequest(null, UUID.randomUUID(), null, null, null, null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.ARTIST_GROUP_NOT_FOUND);
    assertThatThrownBy(
            () ->
                mapPlaceService.findMapPlaces(
                    new MapPlaceListRequest(
                        liz.getId(), san.getArtistGroup().getId(), null, null, null, null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.ARTIST_NOT_IN_GROUP);
  }

  private MapPlaceListRequest byArtist(Artist artist) {
    return new MapPlaceListRequest(artist.getId(), null, null, null, null, null);
  }

  private Place savePlace(String name, double lng, double lat) {
    return placeRepository.save(
        Place.create(
            name,
            PlaceCategory.FANDOM_PLACE,
            "서울",
            GEOMETRY.createPoint(new Coordinate(lng, lat)),
            null,
            null,
            null));
  }

  private void saveEvent(Place place, LocalDate startsOn, LocalDate endsOn) {
    placeEventRepository.save(PlaceEvent.create(place, null, startsOn, endsOn, null, null));
  }
}
