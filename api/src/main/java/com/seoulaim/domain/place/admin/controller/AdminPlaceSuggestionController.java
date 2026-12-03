package com.seoulaim.domain.place.admin.controller;

import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionListResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionUpdateRequest;
import com.seoulaim.domain.place.service.AdminPlaceSuggestionService;
import com.seoulaim.global.config.SwaggerConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 어드민 장소 제보 관리. */
@Tag(name = "Admin")
@SecurityRequirement(name = SwaggerConfig.ADMIN_KEY_SCHEME)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/place-suggestions")
public class AdminPlaceSuggestionController {

  private final AdminPlaceSuggestionService adminPlaceSuggestionService;

  @Operation(summary = "[관리자] 장소 제보 목록 (최신순, 상태 필터, 이메일 마스킹)")
  @GetMapping
  public AdminPlaceSuggestionListResponse getSuggestions(
      @Parameter(description = "received | reviewed | accepted | rejected")
          @RequestParam(required = false)
          String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return adminPlaceSuggestionService.getSuggestions(status, page, size);
  }

  @Operation(summary = "[관리자] 장소 제보 상태·메모 변경 (보낸 값만)")
  @PatchMapping("/{suggestionId}")
  public AdminPlaceSuggestionResponse update(
      @PathVariable UUID suggestionId, @RequestBody AdminPlaceSuggestionUpdateRequest request) {
    return adminPlaceSuggestionService.update(suggestionId, request);
  }
}
