package com.seoulaim.domain.place.dto;

import com.seoulaim.domain.place.entity.PlaceEvent;
import java.time.LocalDate;
import java.util.Collection;

/**
 * 장소 운영 기간 상태 (KST 오늘 기준)
 *
 * <ul>
 *   <li>ALWAYS: 운영 기간 없음 (상시 장소)
 *   <li>ONGOING: 오늘 진행 중인 기간이 있음
 *   <li>UPCOMING: 진행 중인 기간은 없고 시작 전 기간이 있음
 *   <li>ENDED: 모든 기간이 끝남
 * </ul>
 */
public enum PlacePeriodStatus {
  ALWAYS,
  UPCOMING,
  ONGOING,
  ENDED;

  public static PlacePeriodStatus of(Collection<PlaceEvent> events, LocalDate today) {
    if (events.isEmpty()) {
      return ALWAYS;
    }
    if (events.stream().anyMatch(event -> event.isOngoingOn(today))) {
      return ONGOING;
    }
    if (events.stream().anyMatch(event -> event.getStartsOn().isAfter(today))) {
      return UPCOMING;
    }
    return ENDED;
  }

  // 기간 한정 장소가 기간 밖이면 영업 중이 아님
  public boolean isOutOfPeriod() {
    return this == UPCOMING || this == ENDED;
  }
}
