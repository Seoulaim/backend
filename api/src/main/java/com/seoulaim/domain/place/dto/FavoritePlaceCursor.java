package com.seoulaim.domain.place.dto;

import com.seoulaim.domain.place.entity.PlaceFavorite;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

/**
 * 즐겨찾기 목록 cursor. 정렬이 (created_at desc, id desc) 라 두 값을 함께 담는다
 *
 * <ul>
 *   <li>외부에는 상품 목록과 같은 Base64(URL-safe) {@code {sortValue}|{id}} 로 노출
 *   <li>sortValue: 즐겨찾기 등록 시각의 epoch 마이크로초 (timestamptz 정밀도), id: 즐겨찾기 id
 * </ul>
 */
public record FavoritePlaceCursor(Instant createdAt, UUID id) {

  private static final String DELIMITER = "|";

  public static FavoritePlaceCursor of(PlaceFavorite favorite) {
    return new FavoritePlaceCursor(favorite.getCreatedAt(), favorite.getId());
  }

  /** null 또는 빈 문자열이면 첫 페이지로 보고 null 을 반환한다. */
  public static FavoritePlaceCursor decode(String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return null;
    }
    try {
      String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
      int delimiterIndex = decoded.indexOf(DELIMITER);
      if (delimiterIndex < 0) {
        throw new BusinessException(ErrorCode.PLACE_INVALID_CURSOR);
      }
      long micros = Long.parseLong(decoded.substring(0, delimiterIndex));
      UUID id = UUID.fromString(decoded.substring(delimiterIndex + 1));
      return new FavoritePlaceCursor(Instant.EPOCH.plus(micros, ChronoUnit.MICROS), id);
    } catch (IllegalArgumentException | ArithmeticException exception) {
      throw new BusinessException(ErrorCode.PLACE_INVALID_CURSOR);
    }
  }

  public String encode() {
    String raw = ChronoUnit.MICROS.between(Instant.EPOCH, createdAt) + DELIMITER + id;
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }
}
