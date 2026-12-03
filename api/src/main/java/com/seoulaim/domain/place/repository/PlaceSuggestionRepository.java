package com.seoulaim.domain.place.repository;

import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlaceSuggestionRepository extends JpaRepository<PlaceSuggestion, UUID> {

  long countByUserIdAndCreatedAtGreaterThanEqual(UUID userId, Instant from);

  // 어드민 목록: 최신순 (동시각은 id 내림차순, UUID v7)
  Page<PlaceSuggestion> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

  Page<PlaceSuggestion> findAllByStatusOrderByCreatedAtDescIdDesc(
      PlaceSuggestionStatus status, Pageable pageable);

  /** 같은 회원의 동시 제출이 하루 한도를 넘지 않도록, 트랜잭션이 끝날 때까지 회원별 advisory lock 을 잡는다. 건수 확인 전에 호출한다. */
  @Query(
      value =
          "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended("
              + "'place_suggestion:' || CAST(:userId AS text), 0))) AS locked",
      nativeQuery = true)
  int lockForUser(@Param("userId") UUID userId);
}
