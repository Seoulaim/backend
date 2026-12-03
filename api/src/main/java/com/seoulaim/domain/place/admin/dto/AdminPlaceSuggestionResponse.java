package com.seoulaim.domain.place.admin.dto;

import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 어드민 장소 제보 1건.
 *
 * @param author 작성자. 탈퇴 회원은 emailMasked 가 null
 * @param artists 제보 대상 멤버, 회원이 고른 순서. 이후 삭제된 멤버는 이름이 null
 * @param location 주소나 지도 링크 (자유 텍스트)
 * @param language 제보할 때의 앱 언어 (en | ko | zh | ja)
 * @param status 소문자 (received | reviewed | accepted | rejected)
 */
public record AdminPlaceSuggestionResponse(
    UUID id,
    Author author,
    List<Artist> artists,
    String name,
    String story,
    String location,
    String language,
    PlaceSuggestionStatus status,
    String adminMemo,
    Instant createdAt) {

  /**
   * @param emailMasked "ab***@gmail.com" (회원 목록과 같은 규칙)
   */
  public record Author(UUID id, String nickname, String emailMasked) {}

  public record Artist(
      UUID id,
      String nameEn,
      String nameKo,
      UUID artistGroupId,
      String artistGroupNameEn,
      String artistGroupNameKo) {}
}
