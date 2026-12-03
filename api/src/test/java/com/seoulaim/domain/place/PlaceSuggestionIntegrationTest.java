package com.seoulaim.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.seoulaim.domain.artist.entity.Artist;
import com.seoulaim.domain.artist.entity.ArtistGroup;
import com.seoulaim.domain.artist.repository.ArtistGroupRepository;
import com.seoulaim.domain.artist.repository.ArtistRepository;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionListResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionResponse;
import com.seoulaim.domain.place.admin.dto.AdminPlaceSuggestionUpdateRequest;
import com.seoulaim.domain.place.dto.PlaceSuggestionCreateRequest;
import com.seoulaim.domain.place.entity.PlaceSuggestion;
import com.seoulaim.domain.place.entity.PlaceSuggestionStatus;
import com.seoulaim.domain.place.repository.PlaceSuggestionRepository;
import com.seoulaim.domain.place.service.AdminPlaceSuggestionService;
import com.seoulaim.domain.place.service.PlaceSuggestionService;
import com.seoulaim.domain.user.entity.User;
import com.seoulaim.domain.user.repository.UserRepository;
import com.seoulaim.global.exception.BusinessException;
import com.seoulaim.global.exception.ErrorCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Tag("integration")
@SpringBootTest
@Testcontainers
class PlaceSuggestionIntegrationTest {

  @Container @ServiceConnection
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(
          DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

  @Autowired private PlaceSuggestionService placeSuggestionService;
  @Autowired private AdminPlaceSuggestionService adminPlaceSuggestionService;
  @Autowired private PlaceSuggestionRepository placeSuggestionRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private ArtistGroupRepository artistGroupRepository;
  @Autowired private ArtistRepository artistRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  private UUID san;
  private UUID yeosang;

  @BeforeEach
  void setUp() {
    placeSuggestionRepository.deleteAllInBatch();
    ArtistGroup ateez =
        artistGroupRepository.save(
            ArtistGroup.create("ATEEZ-" + UUID.randomUUID(), "에이티즈", null, null, null, null, 0));
    san =
        artistRepository.save(Artist.create(ateez, "SAN", "산", null, null, null, null, 0)).getId();
    yeosang =
        artistRepository
            .save(Artist.create(ateez, "YEOSANG", "여상", null, null, null, null, 1))
            .getId();
  }

  private UUID saveUser(String email) {
    return userRepository.save(User.createWithEmail(email, "hash", "Sora")).getId();
  }

  private UUID submit(UUID userId, String name) {
    return placeSuggestionService
        .submit(
            userId,
            "ko-KR,ko;q=0.9",
            new PlaceSuggestionCreateRequest(
                List.of(yeosang, san), name, "Gopchang spot", "https://naver.me/abc"))
        .id();
  }

  @Test
  @DisplayName("제보가 artist_ids jsonb·기본 상태와 함께 저장되고 어드민 목록에 멤버 이름이 붙는다")
  void submit_저장과어드민조회() {
    UUID userId = saveUser(UUID.randomUUID() + "@test.com");
    UUID id = submit(userId, "Cheongeoram");

    PlaceSuggestion saved = placeSuggestionRepository.findById(id).orElseThrow();
    assertThat(saved.getArtistIds()).containsExactly(yeosang, san);
    assertThat(saved.getLanguage()).isEqualTo("ko");
    assertThat(saved.getStatus()).isEqualTo(PlaceSuggestionStatus.RECEIVED);
    assertThat(saved.getCreatedAt()).isNotNull();

    AdminPlaceSuggestionResponse item =
        adminPlaceSuggestionService.getSuggestions(null, 0, 50).items().get(0);
    assertThat(item.artists())
        .extracting(AdminPlaceSuggestionResponse.Artist::nameEn)
        .containsExactly("YEOSANG", "SAN");
    assertThat(item.artists().get(0).artistGroupNameKo()).isEqualTo("에이티즈");
    assertThat(item.author().emailMasked()).contains("**@test.com");
  }

  @Test
  @DisplayName("같은 회원은 하루 10건까지, 11번째는 PLACE_SUGGESTION_LIMIT_EXCEEDED. 다른 회원은 영향 없음")
  void submit_하루10건() {
    UUID userId = saveUser(UUID.randomUUID() + "@test.com");
    for (int i = 0; i < 10; i++) {
      submit(userId, "Place " + i);
    }

    assertThatThrownBy(() -> submit(userId, "Place 10"))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PLACE_SUGGESTION_LIMIT_EXCEEDED);
    assertThat(placeSuggestionRepository.count()).isEqualTo(10);

    submit(saveUser(UUID.randomUUID() + "@test.com"), "Other");
    assertThat(placeSuggestionRepository.count()).isEqualTo(11);
  }

  @Test
  @DisplayName("어드민 목록은 최신순이고 status 로 거르며, 상태·메모 변경이 저장된다")
  void admin_목록필터와변경() {
    UUID userId = saveUser(UUID.randomUUID() + "@test.com");
    UUID first = submit(userId, "First");
    UUID second = submit(userId, "Second");
    UUID third = submit(userId, "Third");

    assertThat(adminPlaceSuggestionService.getSuggestions(null, 0, 50).items())
        .extracting(AdminPlaceSuggestionResponse::id)
        .containsExactly(third, second, first);

    adminPlaceSuggestionService.update(
        second, new AdminPlaceSuggestionUpdateRequest("rejected", "서울 밖"));

    AdminPlaceSuggestionListResponse rejected =
        adminPlaceSuggestionService.getSuggestions("rejected", 0, 50);
    assertThat(rejected.totalElements()).isEqualTo(1);
    assertThat(rejected.items().get(0).id()).isEqualTo(second);
    assertThat(rejected.items().get(0).adminMemo()).isEqualTo("서울 밖");
    assertThat(adminPlaceSuggestionService.getSuggestions("received", 0, 1).totalElements())
        .isEqualTo(2);
    assertThat(adminPlaceSuggestionService.getSuggestions("received", 0, 1).items())
        .extracting(AdminPlaceSuggestionResponse::id)
        .containsExactly(third);
  }

  @Test
  @DisplayName("place_suggestions 에 (status, created_at) 인덱스와 users FK 가 있다")
  void migration_인덱스와FK() {
    Integer index =
        jdbcTemplate.queryForObject(
            """
            SELECT count(*) FROM pg_indexes
            WHERE tablename = 'place_suggestions'
              AND indexname = 'idx_place_suggestions_status_created_at'
            """,
            Integer.class);
    Integer foreignKeys =
        jdbcTemplate.queryForObject(
            """
            SELECT count(*) FROM information_schema.table_constraints
            WHERE table_name = 'place_suggestions' AND constraint_type = 'FOREIGN KEY'
            """,
            Integer.class);
    assertThat(index).isEqualTo(1);
    assertThat(foreignKeys).isEqualTo(1);
  }
}
