package com.seoulaim.domain.place.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.place.dto.PlaceDetailResponse.ArtistLink;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ArtistPlaceDescriptionTest {

  private final ArtistGroup ateez = ArtistGroup.create("ATEEZ", "에이티즈", null, null, null, null, 1);
  private final Artist san = Artist.create(ateez, "SAN", "산", null, null, null, null, 1);

  @Test
  @DisplayName("언어별 값이 모두 있으면 그 값을 내려주고 기존 description 은 문자열 그대로 둔다")
  void artistLink_언어별값있음_그대로() {
    ArtistPlace artistPlace =
        ArtistPlace.ofArtist(null, san, "legacy", new LocalizedText("Birthday", "생일", "誕生日", "生日"));

    ArtistLink link = ArtistLink.from(artistPlace);

    assertThat(link.description()).isEqualTo("legacy");
    assertThat(link.descriptions()).isEqualTo(new LocalizedText("Birthday", "생일", "誕生日", "生日"));
  }

  @Test
  @DisplayName("언어별 값이 없으면 모든 언어를 기존 description 으로 채운다")
  void artistLink_언어별값없음_기존값대체() {
    ArtistPlace artistPlace = ArtistPlace.ofGroup(null, ateez, "legacy");

    ArtistLink link = ArtistLink.from(artistPlace);

    assertThat(link.description()).isEqualTo("legacy");
    assertThat(link.descriptions())
        .isEqualTo(new LocalizedText("legacy", "legacy", "legacy", "legacy"));
  }

  @Test
  @DisplayName("일부 언어만 있으면 빈 언어만 기존 description 으로 채운다")
  void artistLink_일부언어_빈언어만대체() {
    ArtistPlace artistPlace =
        ArtistPlace.ofArtist(null, san, "legacy", new LocalizedText("Birthday", null, null, "生日"));

    ArtistLink link = ArtistLink.from(artistPlace);

    assertThat(link.descriptions())
        .isEqualTo(new LocalizedText("Birthday", "legacy", "legacy", "生日"));
  }

  @Test
  @DisplayName("기존 description 도 없으면 빈 언어는 null 이다")
  void artistLink_기존값없음_null() {
    ArtistPlace partial =
        ArtistPlace.ofGroup(null, ateez, null, new LocalizedText(null, "생일", null, null));
    ArtistPlace empty = ArtistPlace.ofGroup(null, ateez, null);

    assertThat(ArtistLink.from(partial).descriptions())
        .isEqualTo(new LocalizedText(null, "생일", null, null));
    assertThat(ArtistLink.from(partial).description()).isNull();
    assertThat(ArtistLink.from(empty).descriptions())
        .isEqualTo(new LocalizedText(null, null, null, null));
  }

  @Test
  @DisplayName("언어별 원본 값은 대체값을 섞지 않는다")
  void getDescriptions_원본값() {
    ArtistPlace artistPlace =
        ArtistPlace.ofArtist(null, san, "legacy", new LocalizedText("Birthday", null, null, null));

    assertThat(artistPlace.getDescriptions())
        .isEqualTo(new LocalizedText("Birthday", null, null, null));
  }
}
