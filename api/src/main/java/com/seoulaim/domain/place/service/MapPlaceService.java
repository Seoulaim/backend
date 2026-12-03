package com.seoulaim.domain.place.service;

import com.seoulaim.domain.artist.service.ArtistService;
import com.seoulaim.domain.place.dto.MapPlaceListRequest;
import com.seoulaim.domain.place.dto.MapPlaceListRequest.Bounds;
import com.seoulaim.domain.place.dto.MapPlaceResponse;
import com.seoulaim.domain.place.dto.PlacePeriodStatus;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceEvent;
import com.seoulaim.domain.place.repository.MapPlaceQueryRepository;
import com.seoulaim.domain.place.repository.MapPlaceQueryRepository.MapPlaceLink;
import com.seoulaim.domain.place.repository.PlaceEventRepository;
import com.seoulaim.domain.place.repository.PlaceRepository;
import com.seoulaim.global.common.CursorPageResponse;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 지도 장소 목록 (HM 지도 핀)
 *
 * <ul>
 *   <li>페이지 없이 한 번에 최대 500건 (nextCursor 항상 null)
 *   <li>쿼리 수는 장소 수와 무관: 아티스트 확인, 연결, 장소, 운영 기간, 키워드, 대표 이미지 각 1번
 *   <li>운영 기간 상태는 KST 오늘 기준 PlacePeriodStatus (장소 상세와 같은 판단)
 * </ul>
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MapPlaceService {

  static final int MAX_PLACES = 500;
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private final MapPlaceQueryRepository mapPlaceQueryRepository;
  private final PlaceRepository placeRepository;
  private final PlaceEventRepository placeEventRepository;
  private final PlaceService placeService;
  private final ArtistService artistService;
  private final Clock clock;

  public CursorPageResponse<MapPlaceResponse> findMapPlaces(MapPlaceListRequest request) {
    LocalDate today = LocalDate.ofInstant(clock.instant(), KST);
    List<MapPlaceLink> links = findLinks(request, request.bounds(), today);
    if (links.isEmpty()) {
      return new CursorPageResponse<>(List.of(), null);
    }

    List<UUID> placeIds = links.stream().map(MapPlaceLink::placeId).toList();
    Map<UUID, Place> places =
        placeRepository.findAllById(placeIds).stream()
            .collect(Collectors.toMap(Place::getId, Function.identity()));
    Map<UUID, List<PlaceEvent>> eventsByPlaceId =
        placeEventRepository.findAllByPlaceIdInOrderByStartsOnDescIdDesc(placeIds).stream()
            .collect(Collectors.groupingBy(event -> event.getPlace().getId()));
    Map<UUID, Set<String>> keywordCodes = placeService.findKeywordCodesByPlaceIds(placeIds);
    Map<UUID, List<String>> imageKeys = placeService.findImageKeysByPlaceIds(placeIds);

    List<MapPlaceResponse> items =
        links.stream()
            .map(
                link -> {
                  Place place = places.get(link.placeId());
                  PlacePeriodStatus status =
                      PlacePeriodStatus.of(
                          eventsByPlaceId.getOrDefault(link.placeId(), List.of()), today);
                  // SQL 과 같은 기준으로 한 번 더 확인 (조회 사이 변경 대비)
                  if (place == null || !place.isVisible() || status == PlacePeriodStatus.ENDED) {
                    return null;
                  }
                  List<String> keys = imageKeys.get(link.placeId());
                  return MapPlaceResponse.of(
                      place,
                      List.copyOf(keywordCodes.getOrDefault(link.placeId(), Set.of())),
                      keys == null || keys.isEmpty() ? null : keys.getFirst(),
                      status,
                      link.linkType());
                })
            .filter(item -> item != null)
            .toList();
    return new CursorPageResponse<>(items, null);
  }

  private List<MapPlaceLink> findLinks(
      MapPlaceListRequest request, Bounds bounds, LocalDate today) {
    if (request.artistId() != null) {
      UUID groupId =
          artistService
              .findGroupIdsByArtistIds(List.of(request.artistId()))
              .get(request.artistId());
      if (groupId == null) {
        throw new BusinessException(ErrorCode.ARTIST_NOT_FOUND);
      }
      if (request.artistGroupId() != null && !request.artistGroupId().equals(groupId)) {
        throw new BusinessException(ErrorCode.ARTIST_NOT_IN_GROUP);
      }
      return mapPlaceQueryRepository.findByArtist(
          request.artistId(), groupId, bounds, today, MAX_PLACES);
    }
    if (artistService.findExistingGroupIds(List.of(request.artistGroupId())).isEmpty()) {
      throw new BusinessException(ErrorCode.ARTIST_GROUP_NOT_FOUND);
    }
    return mapPlaceQueryRepository.findByGroup(request.artistGroupId(), bounds, today, MAX_PLACES);
  }
}
