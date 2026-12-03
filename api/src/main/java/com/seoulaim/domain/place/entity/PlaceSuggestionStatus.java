package com.seoulaim.domain.place.entity;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** 장소 제보 처리 상태. 접수 → 검토 → 반영 또는 반려. API 는 소문자. */
public enum PlaceSuggestionStatus {
  RECEIVED,
  REVIEWED,
  ACCEPTED,
  REJECTED;

  @JsonValue
  public String apiValue() {
    return name().toLowerCase(Locale.ROOT);
  }

  /** 대소문자 무시. null·빈 값이거나 모르는 값이면 empty. */
  public static Optional<PlaceSuggestionStatus> parse(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    return Arrays.stream(values())
        .filter(s -> s.name().equalsIgnoreCase(value.strip()))
        .findFirst();
  }
}
