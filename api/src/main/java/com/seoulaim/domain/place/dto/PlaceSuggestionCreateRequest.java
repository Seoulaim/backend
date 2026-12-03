package com.seoulaim.domain.place.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * 장소 제보 (A-5). 문자열은 앞뒤 공백을 지우고 저장한다.
 *
 * @param artistIds 제보 대상 멤버 id 1~5개 (중복·없는 멤버면 400 fields.artistIds)
 * @param name 가게(장소) 이름 1~60자
 * @param story 그곳에서 있었던 일, 300자 이하. 생략·빈 값 가능
 * @param location 주소나 지도 링크 (자유 텍스트) 1~1000자
 */
public record PlaceSuggestionCreateRequest(
    @NotNull(message = "멤버를 1~5명 골라야 합니다") @Size(min = 1, max = 5, message = "멤버를 1~5명 골라야 합니다")
        List<@NotNull(message = "빈 멤버 id 가 있습니다") UUID> artistIds,
    @NotBlank(message = "이름은 1~60자여야 합니다") @Size(max = 60, message = "이름은 1~60자여야 합니다") String name,
    @Size(max = 300, message = "사연은 300자 이하여야 합니다") String story,
    @NotBlank(message = "위치는 1~1000자여야 합니다") @Size(max = 1000, message = "위치는 1~1000자여야 합니다")
        String location) {}
