package com.seoulaim.domain.place.service;

import com.seoulaim.domain.place.dto.FavoritePlaceCursor;
import com.seoulaim.domain.place.dto.FavoritePlaceResponse;
import com.seoulaim.domain.place.entity.Place;
import com.seoulaim.domain.place.entity.PlaceFavorite;
import com.seoulaim.domain.place.repository.PlaceFavoriteRepository;
import com.seoulaim.domain.user.entity.User;
import com.seoulaim.domain.user.service.UserService;
import com.seoulaim.global.common.CursorPageResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 장소 즐겨찾기
 *
 * <ul>
 *   <li>등록·해제 모두 반복 호출해도 결과 동일
 *   <li>등록은 클래스 트랜잭션 없이 실행 → 동시 요청 unique 충돌을 잡아도 롤백 전파 없음
 *   <li>목록은 최근 등록순 (created_at desc, id desc), 숨김 장소 제외
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PlaceFavoriteService {

  private final PlaceFavoriteRepository placeFavoriteRepository;
  private final PlaceService placeService;
  private final UserService userService;

  // 내 즐겨찾기 장소 목록. 쿼리 2번 (즐겨찾기+장소, 대표 이미지)
  @Transactional(readOnly = true)
  public CursorPageResponse<FavoritePlaceResponse> findFavoritePlaces(
      UUID userId, String cursor, int size) {
    FavoritePlaceCursor after = FavoritePlaceCursor.decode(cursor);
    Limit limit = Limit.of(size + 1);
    List<PlaceFavorite> favorites =
        after == null
            ? placeFavoriteRepository.findVisibleByUserId(userId, limit)
            : placeFavoriteRepository.findVisibleByUserIdAfter(
                userId, after.createdAt(), after.id(), limit);

    boolean hasNext = favorites.size() > size;
    List<PlaceFavorite> page = hasNext ? favorites.subList(0, size) : favorites;
    if (page.isEmpty()) {
      return new CursorPageResponse<>(List.of(), null);
    }

    Map<UUID, List<String>> imageKeys =
        placeService.findImageKeysByPlaceIds(
            page.stream().map(favorite -> favorite.getPlace().getId()).toList());
    List<FavoritePlaceResponse> items =
        page.stream()
            .map(
                favorite -> {
                  List<String> keys = imageKeys.get(favorite.getPlace().getId());
                  return FavoritePlaceResponse.of(
                      favorite, keys == null || keys.isEmpty() ? null : keys.getFirst());
                })
            .toList();
    String nextCursor = hasNext ? FavoritePlaceCursor.of(page.getLast()).encode() : null;
    return new CursorPageResponse<>(items, nextCursor);
  }

  public void addFavorite(UUID userId, UUID placeId) {
    Place place = placeService.getPlace(placeId);
    if (placeFavoriteRepository.existsByUserIdAndPlaceId(userId, placeId)) {
      return;
    }
    User user = userService.getUser(userId);
    try {
      placeFavoriteRepository.save(PlaceFavorite.create(user, place));
    } catch (DataIntegrityViolationException exception) {
      // 같은 요청이 동시에 들어와 먼저 등록됨 → 결과 동일
    }
  }

  // 회원 탈퇴용. 벌크 delete 가 영속성 컨텍스트를 비우므로 호출 후 엔티티는 다시 조회
  @Transactional
  public void deleteAllFavoritesOfUser(UUID userId) {
    placeFavoriteRepository.deleteAllByUserId(userId);
  }

  @Transactional
  public void removeFavorite(UUID userId, UUID placeId) {
    placeFavoriteRepository.deleteByUserIdAndPlaceId(userId, placeId);
  }
}
