package com.seoulaim.domain.place.admin.dto;

import com.seoulaim.domain.place.dto.PlaceDetailResponse;
import com.seoulaim.domain.place.entity.ArtistPlace;
import com.seoulaim.domain.place.entity.LocalizedText;
import java.util.UUID;

/**
 * 어드민 장소 상세의 아티스트 연결 (수정 폼용)
 *
 * <ul>
 *   <li>artistId·artistNameEn·artistNames: 그룹 단위 연결이면 null
 *   <li>description: 언어 구분 없는 기존 문구
 *   <li>descriptions: 언어별 원본 값. 공개 응답과 달리 description 으로 대체하지 않는다 (빈 언어는 null)
 * </ul>
 */
public record AdminPlaceArtistResponse(
    UUID artistGroupId,
    String artistGroupNameEn,
    UUID artistId,
    String artistNameEn,
    String description,
    LocalizedText artistGroupNames,
    LocalizedText artistNames,
    LocalizedText descriptions) {

  public static AdminPlaceArtistResponse from(ArtistPlace artistPlace) {
    boolean groupLink = artistPlace.getArtist() == null;
    return new AdminPlaceArtistResponse(
        artistPlace.getArtistGroup().getId(),
        artistPlace.getArtistGroup().getNameEn(),
        groupLink ? null : artistPlace.getArtist().getId(),
        groupLink ? null : artistPlace.getArtist().getNameEn(),
        artistPlace.getDescription(),
        PlaceDetailResponse.namesOf(artistPlace.getArtistGroup()),
        groupLink ? null : PlaceDetailResponse.namesOf(artistPlace.getArtist()),
        artistPlace.getDescriptions());
  }
}
