package com.seoulaim.domain.place.dto;

/**
 * 지도 장소 목록에서 조회 대상과 장소의 연결 방식
 *
 * <ul>
 *   <li>ARTIST: 멤버에 직접 연결된 장소 (그룹 조회에서는 그 그룹 멤버 연결이 하나라도 있는 장소)
 *   <li>GROUP: 그룹 단위로만 연결된 장소 (artist_places.artist_id 가 null)
 *   <li>둘 다 해당하면 ARTIST
 * </ul>
 */
public enum PlaceLinkType {
  ARTIST,
  GROUP
}
