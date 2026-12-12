package com.geupjido.match.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.UUID;
import java.util.stream.StreamSupport;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geupjido.match.model.GeneratedMatchGame;
import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.Matchup;
import com.geupjido.match.model.WorldcupGameMode;
import com.geupjido.match.repository.MatchCandidateRepository;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.match.service.MatchGenerationService;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class WorldcupSelectionMapApiIT {

	private static final String PATH = "/api/v1/worldcup/selections/map";
	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private MatchCandidateRepository candidateRepository;
	@Autowired private MatchGenerationService generator;
	@Autowired private WorldcupGameRepository gameRepository;
	@Autowired private JdbcTemplate jdbcTemplate;

	@Test
	void 쿠키가_없어도_모든_서비스_권역의_비교_없음_상태를_반환하며_쿠키를_만들지_않는다()
		throws Exception {
		var response = mockMvc.perform(get(PATH)).andExpect(status().isOk())
			.andReturn().getResponse();
		JsonNode body = objectMapper.readTree(response.getContentAsString());
		assertThat(body.path("zones").size()).isGreaterThan(0);
		assertThat(body.path("zones")).allSatisfy(zone -> {
			assertThat(zone.path("comparisonCount").asLong()).isZero();
			assertThat(zone.path("selectionCount").asLong()).isZero();
			assertThat(zone.path("selectionRatePercent").isNull()).isTrue();
			assertThat(zone.path("band").asText()).isEqualTo("NO_COMPARISON");
		});
		assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
		assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
	}

	@Test
	void 지난_날과_오늘의_권역간_선택만_누적하고_다른_모드와_넘김을_제외한다()
		throws Exception {
		String zoneId = baseZoneId();
		GeneratedMatchGame generated = generator.generateForZone(zoneId);
		Matchup cross = generated.matchups().stream()
			.filter(match -> match.type() == MatchType.CROSS_ZONE).findFirst().orElseThrow();
		Matchup within = generated.matchups().stream()
			.filter(match -> match.type() == MatchType.WITHIN_ZONE).findFirst().orElseThrow();
		assertThat(cross.left().zoneId()).isNotEqualTo(cross.right().zoneId());
		GeneratedMatchGame crossGame = repeatedGame(generated, oldCardZoneIds(cross));
		GeneratedMatchGame withinGame = repeatedGame(generated, within);
		UUID anonymousId = UUID.randomUUID();
		Instant dayStart = LocalDate.now(KOREA_TIME).atStartOfDay(KOREA_TIME).toInstant();

		long pastGame = gameRepository.save(anonymousId, crossGame,
			dayStart.minusSeconds(2 * 86400L)).id();
		vote(pastGame, 1, cross, cross.left().complexId());
		jdbcTemplate.update("UPDATE worldcup_vote SET selected_at = ? "
			+ "WHERE game_id = ? AND round_number = 1",
			java.sql.Timestamp.from(dayStart.minusSeconds(2 * 86400L).plusSeconds(10)),
			pastGame);
		gameRepository.saveSkip(pastGame, 2);
		JsonNode firstChoice = response(anonymousId);
		assertThat(zone(firstChoice, cross.left().zoneId())
			.path("comparisonCount").asLong()).isEqualTo(1);
		assertThat(zone(firstChoice, cross.left().zoneId())
			.path("selectionCount").asLong()).isEqualTo(1);
		assertThat(zone(firstChoice, cross.right().zoneId())
			.path("selectionCount").asLong()).isZero();
		long todayGame = gameRepository.save(anonymousId, crossGame,
			dayStart.plusSeconds(1)).id();
		vote(todayGame, 1, cross, cross.right().complexId());
		long sameZoneGame = gameRepository.save(anonymousId, withinGame,
			dayStart.plusSeconds(2)).id();
		vote(sameZoneGame, 1, within, within.left().complexId());
		GeneratedMatchGame zoneComparison = generator.generateWithinZone(zoneId);
		Matchup zonePair = zoneComparison.matchups().get(0);
		long zoneGame = gameRepository.save(anonymousId, zoneComparison,
			dayStart.plusSeconds(3), WorldcupGameMode.ZONE_COMPLEX).id();
		vote(zoneGame, 1, zonePair, zonePair.left().complexId());
		long otherVisitor = gameRepository.save(UUID.randomUUID(), crossGame,
			dayStart.plusSeconds(4)).id();
		vote(otherVisitor, 1, cross, cross.left().complexId());

		JsonNode body = response(anonymousId);
		JsonNode left = zone(body, cross.left().zoneId());
		JsonNode right = zone(body, cross.right().zoneId());
		assertThat(left.path("comparisonCount").asLong()).isEqualTo(2);
		assertThat(right.path("comparisonCount").asLong()).isEqualTo(2);
		assertThat(left.path("selectionCount").asLong()).isEqualTo(1);
		assertThat(right.path("selectionCount").asLong()).isEqualTo(1);
		assertThat(left.path("selectionRatePercent").asInt()).isEqualTo(50);
		assertThat(left.path("band").asText()).isEqualTo("LOW_SAMPLE");
		assertThat(left.path("hasSelection").asBoolean()).isTrue();
	}

	@Test
	void 개인_기록_100건보다_오래된_선택도_지도에_누적한다() throws Exception {
		String zoneId = baseZoneId();
		GeneratedMatchGame generated = generator.generateForZone(zoneId);
		Matchup cross = generated.matchups().stream()
			.filter(match -> match.type() == MatchType.CROSS_ZONE).findFirst().orElseThrow();
		GeneratedMatchGame game = repeatedGame(generated, cross);
		UUID anonymousId = UUID.randomUUID();
		Instant dayStart = LocalDate.now(KOREA_TIME).atStartOfDay(KOREA_TIME).toInstant();
		for (int gameIndex = 0; gameIndex < 11; gameIndex++) {
			long gameId = gameRepository.save(anonymousId, game,
				dayStart.minusSeconds((11L - gameIndex) * 86400)).id();
			for (int round = 1; round <= 10; round++) {
				vote(gameId, round, cross, cross.left().complexId());
			}
		}

		JsonNode body = response(anonymousId);
		assertThat(zone(body, cross.left().zoneId()).path("comparisonCount").asLong())
			.isEqualTo(110);
		assertThat(zone(body, cross.left().zoneId()).path("selectionCount").asLong())
			.isEqualTo(110);
		assertThat(zone(body, cross.left().zoneId()).path("band").asText())
			.isEqualTo("AT_LEAST_70");
		assertThat(zone(body, cross.right().zoneId()).path("comparisonCount").asLong())
			.isEqualTo(110);
		assertThat(zone(body, cross.right().zoneId()).path("selectionCount").asLong())
			.isZero();
	}

	@Test
	void OpenAPI에_내_선택_지도_경로가_포함된다() throws Exception {
		JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(docs.path("paths").has(PATH)).isTrue();
	}

	private String baseZoneId() {
		return candidateRepository.findActiveZones().stream()
			.filter(zone -> zone.activeComplexCount() >= 5)
			.findFirst().orElseThrow().zoneId();
	}

	private static GeneratedMatchGame repeatedGame(GeneratedMatchGame original,
		Matchup matchup) {
		return new GeneratedMatchGame(original.baseZoneId(), original.tierRangeUsed(),
			Collections.nCopies(10, matchup));
	}

	private static Matchup oldCardZoneIds(Matchup matchup) {
		return new Matchup(matchup.type(), oldCardZoneId(matchup.left()),
			oldCardZoneId(matchup.right()));
	}

	private static MatchCard oldCardZoneId(MatchCard card) {
		return new MatchCard(card.complexId(), card.name(), card.cityName(), card.zoneName(),
			card.zoneTier(), card.households(), card.approvalYear(), card.representativeSale(),
			null, null, null);
	}

	private void vote(long gameId, int round, Matchup matchup, String selectedComplexId) {
		gameRepository.saveVote(gameId, round, matchup.left().complexId(),
			matchup.right().complexId(), selectedComplexId);
	}

	private JsonNode response(UUID anonymousId) throws Exception {
		return objectMapper.readTree(mockMvc.perform(get(PATH).cookie(
			new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString())))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
	}

	private static JsonNode zone(JsonNode body, String zoneId) {
		return StreamSupport.stream(body.path("zones").spliterator(), false)
			.filter(zone -> zoneId.equals(zone.path("zoneId").asText()))
			.findFirst().orElseThrow();
	}
}
