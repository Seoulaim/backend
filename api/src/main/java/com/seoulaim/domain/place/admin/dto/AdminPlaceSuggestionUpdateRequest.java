package com.seoulaim.domain.place.admin.dto;

/**
 * 장소 제보 처리. 보낸 값만 바꾼다.
 *
 * @param status received | reviewed | accepted | rejected (대소문자 무시). null 이면 그대로
 * @param memo 어드민 전용 메모, 최대 2000자. null 이면 그대로, 빈 문자열이면 지운다
 */
public record AdminPlaceSuggestionUpdateRequest(String status, String memo) {}
