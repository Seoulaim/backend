package com.seoulaim.domain.place.repository;

import com.seoulaim.domain.place.entity.PlaceFavorite;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlaceFavoriteRepository extends JpaRepository<PlaceFavorite, UUID> {

  boolean existsByUserIdAndPlaceId(UUID userId, UUID placeId);

  // 즐겨찾기 목록 첫 페이지: 최근 등록순, 숨김 장소 제외. 장소는 함께 조회 (N+1 방지)
  @Query(
      """
              SELECT f FROM PlaceFavorite f
              JOIN FETCH f.place p
              WHERE f.user.id = :userId AND p.visible = true
              ORDER BY f.createdAt DESC, f.id DESC
              """)
  List<PlaceFavorite> findVisibleByUserId(@Param("userId") UUID userId, Limit limit);

  // 즐겨찾기 목록 다음 페이지: (createdAt, id) 가 cursor 보다 뒤인 것
  @Query(
      """
              SELECT f FROM PlaceFavorite f
              JOIN FETCH f.place p
              WHERE f.user.id = :userId AND p.visible = true
                AND (f.createdAt < :createdAt OR (f.createdAt = :createdAt AND f.id < :id))
              ORDER BY f.createdAt DESC, f.id DESC
              """)
  List<PlaceFavorite> findVisibleByUserIdAfter(
      @Param("userId") UUID userId,
      @Param("createdAt") Instant createdAt,
      @Param("id") UUID id,
      Limit limit);

  @Modifying
  @Query("DELETE FROM PlaceFavorite f WHERE f.user.id = :userId AND f.place.id = :placeId")
  void deleteByUserIdAndPlaceId(@Param("userId") UUID userId, @Param("placeId") UUID placeId);

  // 회원 탈퇴용. 벌크 delete → 영속성 컨텍스트 비움
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("DELETE FROM PlaceFavorite f WHERE f.user.id = :userId")
  void deleteAllByUserId(@Param("userId") UUID userId);

  @Modifying(flushAutomatically = true)
  @Query("DELETE FROM PlaceFavorite f WHERE f.place.id = :placeId")
  void deleteAllByPlaceId(@Param("placeId") UUID placeId);
}
