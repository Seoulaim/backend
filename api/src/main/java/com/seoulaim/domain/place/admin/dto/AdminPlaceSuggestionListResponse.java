package com.seoulaim.domain.place.admin.dto;

import java.util.List;

/** 어드민 장소 제보 목록 한 페이지 (최신순). 어드민 회원·결제 목록과 같은 page 형태. */
public record AdminPlaceSuggestionListResponse(
    List<AdminPlaceSuggestionResponse> items, int page, int size, long totalElements) {}
