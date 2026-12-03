package com.seoulaim.domain.place.entity;

import com.seoulaim.global.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 장소 제보 (A-5). 회원이 고른 멤버와 가게 이름·사연·위치(자유 텍스트)를 어드민이 검토한다.
 *
 * <p>다른 도메인 엔티티를 참조하지 않으려고 userId·artistIds 만 보관한다. user_id 는 DB FK 가 있고, artist_ids 는 접수 시 검증한
 * jsonb 배열이다. 장소 등록·회원 알림은 하지 않는다.
 */
@Getter
@Entity
@Table(name = "place_suggestions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlaceSuggestion extends BaseEntity {

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "name", nullable = false, length = 60)
  private String name;

  @Column(name = "story", length = 300)
  private String story;

  // 주소나 지도 링크 (자유 텍스트)
  @Column(name = "location_text", nullable = false, length = 1000)
  private String locationText;

  // 요청 순서
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "artist_ids", nullable = false, columnDefinition = "jsonb")
  private List<UUID> artistIds;

  // 제보할 때의 앱 언어 (en|ko|zh|ja)
  @Column(name = "language", nullable = false, length = 5)
  private String language;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PlaceSuggestionStatus status;

  // 어드민 전용 메모
  @Column(name = "admin_memo", columnDefinition = "text")
  private String adminMemo;

  public static PlaceSuggestion create(
      UUID userId,
      List<UUID> artistIds,
      String name,
      String story,
      String locationText,
      String language) {
    PlaceSuggestion suggestion = new PlaceSuggestion();
    suggestion.userId = userId;
    suggestion.artistIds = List.copyOf(artistIds);
    suggestion.name = name;
    suggestion.story = story;
    suggestion.locationText = locationText;
    suggestion.language = language;
    suggestion.status = PlaceSuggestionStatus.RECEIVED;
    return suggestion;
  }

  public void changeStatus(PlaceSuggestionStatus status) {
    this.status = status;
  }

  /** null 이나 빈 문자열이면 지운다. */
  public void changeAdminMemo(String memo) {
    this.adminMemo = memo == null || memo.isBlank() ? null : memo;
  }
}
