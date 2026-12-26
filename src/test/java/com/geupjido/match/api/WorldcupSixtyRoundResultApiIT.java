package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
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
import com.geupjido.match.repository.WorldcupSixtyRoundResultRepository;
import com.geupjido.match.service.MatchGenerationService;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class WorldcupSixtyRoundResultApiIT {

	private static final String PATH = "/api/v1/worldcup/results/60";
	private static final String LATEST_PATH = PATH + "/latest";
	private static final String ROUND_TEN = "/api/v1/worldcup/games/current/rounds/10";
	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");
	private static final Instant NOW = Instant.parse("2026-12-26T03:00:00Z");
	private static final LocalDate TODAY = LocalDate.ofInstant(NOW, KOREA_TIME);

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private MatchCandidateRepository candidateRepository;
	@Autowired private MatchGenerationService generator;
	@Autowired private WorldcupGameRepository gameRepository;
	@Autowired private WorldcupSixtyRoundResultRepository resultRepository;
	@Autowired private JdbcTemplate jdbcTemplate;

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfig {
		@Bean
		@Primary
		Clock resultTestClock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}

	@Test
	void OpenAPI에_60판_결과_경로가_포함된다() throws Exception {
		JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(docs.path("paths").has(PATH)).isTrue();
		assertThat(docs.path("paths").path(LATEST_PATH).path("get").path("responses").has("404")).isTrue();
	}

	@Test
	void 쉰아홉_판은_미완료이고_예순_판_완료_후에는_저장된_카드로_같은_결과를_재조회한다()
		throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Cookie cookie = new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
		GeneratedMatchGame game = fixedGame();
		Matchup matchup = game.matchups().get(0);
		saveRounds(anonymousId, game, TODAY, 59, 10);
		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));

		mockMvc.perform(put(ROUND_TEN + "/skip").cookie(cookie))
			.andExpect(status().isOk());
		JsonNode result = objectMapper.readTree(mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.resultRounds").value(60))
			.andExpect(jsonPath("$.selectedRounds").value(10))
			.andExpect(jsonPath("$.skippedRounds").value(50))
			.andExpect(jsonPath("$.representativeType").value("LOCATION"))
			.andExpect(jsonPath("$.strength").value("CLEAR"))
			.andExpect(jsonPath("$.metrics[0].eligibleRounds").value(10))
			.andExpect(jsonPath("$.metrics[0].supportingRounds").value(10))
			.andExpect(jsonPath("$.metrics[0].percent").value(100.0))
			.andReturn().getResponse().getContentAsString());

		jdbcTemplate.update("UPDATE zone SET tier = 4.0, initial_tier = 4.0 WHERE id = ?",
			matchup.left().zoneId());
		jdbcTemplate.update("UPDATE complex SET price = price + 1000 WHERE id = ?",
			matchup.left().complexId());
		JsonNode reopened = objectMapper.readTree(mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(reopened).isEqualTo(result);
	}

	@Test
	void 저장_이전의_마지막_완료일을_복원하고_새날_예순_번째_넘김으로_교체한다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Cookie cookie = new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
		GeneratedMatchGame game = fixedGame();
		LocalDate yesterday = TODAY.minusDays(1);
		saveRounds(anonymousId, game, TODAY.minusDays(2), 60, 0);
		saveRounds(anonymousId, game, yesterday, 60, 10);
		saveRounds(anonymousId, game, TODAY, 59, 0);
		GeneratedMatchGame zoneGame = generator.generateWithinZone(game.baseZoneId());
		long zoneGameId = gameRepository.save(anonymousId, zoneGame, NOW, WorldcupGameMode.ZONE_COMPLEX).id();
		for (int round = 1; round < 10; round++) {
			gameRepository.saveSkip(zoneGameId, round);
		}
		mockMvc.perform(put("/api/v1/worldcup/zones/{zoneId}/games/current/rounds/10/skip",
				game.baseZoneId()).cookie(cookie))
			.andExpect(status().isOk());
		assertThat(resultRepository.findLatest(anonymousId)).isEmpty();

		mockMvc.perform(get(LATEST_PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value(yesterday.toString()))
			.andExpect(jsonPath("$.selectedRounds").value(10));
		var restored = resultRepository.findLatest(anonymousId).orElseThrow();
		assertThat(restored.date()).isEqualTo(yesterday);
		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isConflict());

		mockMvc.perform(put(ROUND_TEN + "/skip").cookie(cookie)).andExpect(status().isOk());
		mockMvc.perform(put(ROUND_TEN + "/skip").cookie(cookie)).andExpect(status().isOk());
		assertThat(resultRepository.findLatest(anonymousId).orElseThrow().date()).isEqualTo(TODAY);
		resultRepository.saveLatest(anonymousId, NOW, restored);

		mockMvc.perform(get(LATEST_PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value(TODAY.toString()))
			.andExpect(jsonPath("$.skippedRounds").value(60))
			.andExpect(jsonPath("$.representativeType").value(nullValue()))
			.andExpect(jsonPath("$.metrics[0].state").value("INSUFFICIENT"));
	}

	@Test
	void 예순_번째_선택_요청에서_결과가_저장되고_다른_방문자에게_노출되지_않는다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Cookie cookie = new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
		GeneratedMatchGame game = fixedGame();
		saveRounds(anonymousId, game, TODAY, 59, 0);

		mockMvc.perform(get(LATEST_PATH).cookie(cookie))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_FOUND"));

		mockMvc.perform(put(ROUND_TEN + "/vote").cookie(cookie)
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
					new WorldcupVoteRequest(game.matchups().get(9).left().complexId()))))
			.andExpect(status().isOk());
		assertThat(resultRepository.findLatest(anonymousId).orElseThrow().result().selectedRounds())
			.isEqualTo(1);
		mockMvc.perform(get(LATEST_PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value(TODAY.toString()))
			.andExpect(jsonPath("$.skippedRounds").value(59));
		mockMvc.perform(get(LATEST_PATH)
				.cookie(new Cookie(AnonymousVisitorCookie.NAME, UUID.randomUUID().toString())))
			.andExpect(status().isNotFound());
	}

	private void saveRounds(UUID anonymousId, GeneratedMatchGame game,
		LocalDate date, int totalRounds, int selectedRounds) {
		Instant dayStart = date.atStartOfDay(KOREA_TIME).toInstant();
		for (int offset = 0; offset < totalRounds; offset += 10) {
			long gameId = gameRepository.save(anonymousId, game, dayStart.plusSeconds(offset)).id();
			int rounds = Math.min(10, totalRounds - offset);
			for (int round = 1; round <= rounds; round++) {
				if (offset + round <= selectedRounds) {
					Matchup matchup = game.matchups().get(round - 1);
					gameRepository.saveVote(gameId, round, matchup.left().complexId(),
						matchup.right().complexId(), matchup.left().complexId());
				} else {
					gameRepository.saveSkip(gameId, round);
				}
			}
			if (rounds == 10) {
				gameRepository.complete(gameId);
			}
		}
	}

	private GeneratedMatchGame fixedGame() {
		String zoneId = candidateRepository.findActiveZones().stream()
			.filter(zone -> zone.activeComplexCount() >= 5)
			.findFirst().orElseThrow().zoneId();
		GeneratedMatchGame generated = generator.generateForZone(zoneId);
		Matchup original = generated.matchups().stream()
			.filter(match -> match.type() == MatchType.CROSS_ZONE)
			.findFirst().orElseThrow();
		Matchup fixed = new Matchup(MatchType.CROSS_ZONE,
			withValues(original.left(), "1.0", 2000, 500, 120),
			withValues(original.right(), "3.0", 2010, 1000, 100));
		return new GeneratedMatchGame(generated.baseZoneId(),
			generated.tierRangeUsed(), java.util.Collections.nCopies(10, fixed));
	}

	private static MatchCard withValues(MatchCard card, String tier,
		int approvalYear, int households, int price) {
		return new MatchCard(card.complexId(), card.name(), card.cityName(), card.zoneName(),
			card.zoneTier(), households, approvalYear,
			new MatchCard.RepresentativeSale(new BigDecimal("50"), price,
				LocalDate.of(2026, 12, 1)),
			card.zoneId(), card.regionCode(), new BigDecimal(tier));
	}
}
