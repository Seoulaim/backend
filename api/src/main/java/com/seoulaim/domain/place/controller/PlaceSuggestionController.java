package com.seoulaim.domain.place.controller;

import com.seoulaim.domain.place.dto.PlaceSuggestionCreateRequest;
import com.seoulaim.domain.place.dto.PlaceSuggestionCreateResponse;
import com.seoulaim.domain.place.service.PlaceSuggestionService;
import com.seoulaim.global.common.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Place")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/place-suggestions")
public class PlaceSuggestionController {

  private final PlaceSuggestionService placeSuggestionService;

  @Operation(summary = "장소 제보 (멤버 1~5명, 하루 10건)")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public PlaceSuggestionCreateResponse submit(
      @Parameter(hidden = true) @CurrentUserId UUID userId,
      @Parameter(description = "제보 언어 (없거나 지원 언어가 없으면 회원 언어 설정)")
          @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
          String acceptLanguage,
      @Valid @RequestBody PlaceSuggestionCreateRequest request) {
    return placeSuggestionService.submit(userId, acceptLanguage, request);
  }
}
