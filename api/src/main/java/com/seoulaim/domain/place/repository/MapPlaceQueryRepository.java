package com.seoulaim.domain.place.repository;

import com.seoulaim.domain.place.dto.MapPlaceListRequest.Bounds;
import com.seoulaim.domain.place.dto.PlaceLinkType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 지도 장소 목록용 연결 조회 (PostGIS 범위 조건 → 네이티브 SQL)
 *
 * <ul>
 *   <li>노출 장소만, 운영 기간이 모두 끝난 장소(ENDED) 제외 — PlacePeriodStatus 와 같은 기준을 SQL 로 옮겨 LIMIT 전에 거른다
 *   <li>bounds 는 {@code location && ST_MakeEnvelope(...)} → GIST 인덱스 idx_places_location 사용. 조건이 있을
 *       때만 SQL 에 넣는다 (OR 로 끄면 인덱스를 못 탐)
 *   <li>장소별 한 행. 멤버 직접 연결이 하나라도 있으면 ARTIST
 * </ul>
 */
@Repository
@RequiredArgsConstructor
public class MapPlaceQueryRepository {

  private final NamedParameterJdbcTemplate jdbcTemplate;

  public record MapPlaceLink(UUID placeId, PlaceLinkType linkType) {}

  // 멤버 직접 연결 + 그 멤버 그룹의 그룹 단위 연결
  public List<MapPlaceLink> findByArtist(
      UUID artistId, UUID artistGroupId, Bounds bounds, LocalDate today, int limit) {
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("artistId", artistId)
            .addValue("artistGroupId", artistGroupId);
    String target =
        "(ap.artist_id = :artistId"
            + " OR (ap.artist_id IS NULL AND ap.artist_group_id = :artistGroupId))";
    return find(target, params, bounds, today, limit);
  }

  // 그룹 단위 연결 + 그 그룹 멤버 연결 전체
  public List<MapPlaceLink> findByGroup(
      UUID artistGroupId, Bounds bounds, LocalDate today, int limit) {
    MapSqlParameterSource params =
        new MapSqlParameterSource().addValue("artistGroupId", artistGroupId);
    return find("ap.artist_group_id = :artistGroupId", params, bounds, today, limit);
  }

  private List<MapPlaceLink> find(
      String targetCondition,
      MapSqlParameterSource params,
      Bounds bounds,
      LocalDate today,
      int limit) {
    StringBuilder sql =
        new StringBuilder(
            """
            SELECT ap.place_id, bool_or(ap.artist_id IS NOT NULL) AS artist_linked
            FROM artist_places ap
            JOIN places p ON p.id = ap.place_id
            WHERE p.visible
              AND\s""");
    sql.append(targetCondition)
        .append(
            """

              AND (NOT EXISTS (SELECT 1 FROM place_events e WHERE e.place_id = p.id)
                   OR EXISTS (SELECT 1 FROM place_events e
                              WHERE e.place_id = p.id AND e.ends_on >= :today))
            """);
    if (bounds != null) {
      sql.append(
          "  AND p.location && ST_MakeEnvelope(:minLng, :minLat, :maxLng, :maxLat, 4326)::geography\n");
      params
          .addValue("minLng", bounds.minLng())
          .addValue("minLat", bounds.minLat())
          .addValue("maxLng", bounds.maxLng())
          .addValue("maxLat", bounds.maxLat());
    }
    sql.append("GROUP BY ap.place_id\nORDER BY ap.place_id\nLIMIT :limit");
    params.addValue("today", today).addValue("limit", limit);

    return jdbcTemplate.query(
        sql.toString(),
        params,
        (rs, rowNum) ->
            new MapPlaceLink(
                rs.getObject("place_id", UUID.class),
                rs.getBoolean("artist_linked") ? PlaceLinkType.ARTIST : PlaceLinkType.GROUP));
  }
}
