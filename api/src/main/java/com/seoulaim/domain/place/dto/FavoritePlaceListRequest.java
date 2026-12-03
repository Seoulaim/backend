package com.seoulaim.domain.place.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

// 즐겨찾기 장소 목록. size 미입력 시 50, 최대 100
public record FavoritePlaceListRequest(String cursor, @Min(1) @Max(100) Integer size) {

  private static final int DEFAULT_SIZE = 50;

  public int sizeOrDefault() {
    return size == null ? DEFAULT_SIZE : size;
  }
}
