package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class WorldcupThirtyRoundResultApiIT {

	private static final String PATH = "/api/v1/worldcup/results/30";
	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private MatchCandidateRepository candidateRepository;

	@Autowired
	private MatchGenerationService generator;

	@Autowired
	private WorldcupGameRepository gameRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void OpenAPI에_30판_결과_경로가_포함된다() throws Exception {
		JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(docs.path("paths").has(PATH)).isTrue();
	}

	@Test
	void 전날_일반_월드컵과_오늘_권역_단지_비교는_오늘_30판_결과에_들어가지_않는다()
		throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Instant todayStart = LocalDate.now(KOREA_TIME)
			.atStartOfDay(KOREA_TIME).toInstant();
		GeneratedMatchGame game = fixedInitialTiers();
		String zoneId = game.baseZoneId();
		GeneratedMatchGame zoneComparison = generator.generateWithinZone(zoneId);
		for (int gameIndex = 0; gameIndex < 3; gameIndex++) {
			long yesterdayGame = gameRepository.save(anonymousId, game,
				todayStart.minusSeconds(gameIndex + 1)).id();
			long zoneGame = gameRepository.save(anonymousId, zoneComparison,
				todayStart.plusSeconds(gameIndex + 1), WorldcupGameMode.ZONE_COMPLEX).id();
			for (int round = 1; round <= 10; round++) {
				gameRepository.saveSkip(yesterdayGame, round);
				gameRepository.saveSkip(zoneGame, round);
			}
		}

		mockMvc.perform(get(PATH).cookie(new Cookie(AnonymousVisitorCookie.NAME,
			anonymousId.toString())))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));
	}

	@Test
	void 서른_판_완료_후_결과를_열고_예순_판_진행과_현재_데이터_변경_후에도_같이_재조회한다()
		throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Cookie cookie = new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
		LocalDate today = LocalDate.now(KOREA_TIME);
		Instant dayStart = today.atStartOfDay(KOREA_TIME).toInstant();
		GeneratedMatchGame game = fixedInitialTiers();

		int compared = 0;
		long thirdGameId = 0;
		for (int gameIndex = 0; gameIndex < 3; gameIndex++) {
			long gameId = gameRepository.save(anonymousId, game,
				dayStart.plusSeconds(gameIndex + 1)).id();
			if (gameIndex == 2) {
				thirdGameId = gameId;
			}
			int lastRound = gameIndex == 2 ? 9 : 10;
			for (int round = 1; round <= lastRound; round++) {
				Matchup matchup = game.matchups().get(round - 1);
				if (matchup.type() == MatchType.CROSS_ZONE && compared < 10) {
					String selected = compared < 7
						? matchup.left().complexId() : matchup.right().complexId();
					gameRepository.saveVote(gameId, round, matchup.left().complexId(),
						matchup.right().complexId(), selected);
					compared++;
				} else {
					gameRepository.saveSkip(gameId, round);
				}
			}
		}
		assertThat(compared).isEqualTo(10);
		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));

		gameRepository.saveSkip(thirdGameId, 10);
		JsonNode result = objectMapper.readTree(mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value("READY"))
			.andExpect(jsonPath("$.tendency").value("ALIGNED"))
			.andExpect(jsonPath("$.selectedRounds").value(10))
			.andExpect(jsonPath("$.skippedRounds").value(20))
			.andExpect(jsonPath("$.alignedRounds").value(7))
			.andExpect(jsonPath("$.differentRounds").value(3))
			.andExpect(jsonPath("$.alignedPercent").value(70.0))
			.andReturn().getResponse().getContentAsString());

		MatchCard left = game.matchups().stream()
			.filter(matchup -> matchup.type() == MatchType.CROSS_ZONE)
			.findFirst().orElseThrow().left();
		jdbcTemplate.update("UPDATE zone SET tier = 4.0, initial_tier = 4.0 WHERE id = ?",
			left.zoneId());
		jdbcTemplate.update("UPDATE complex SET price = price + 1000 WHERE id = ?",
			left.complexId());
		for (int gameIndex = 3; gameIndex < 6; gameIndex++) {
			long gameId = gameRepository.save(anonymousId, game,
				dayStart.plusSeconds(gameIndex + 1)).id();
			for (int round = 1; round <= 10; round++) {
				gameRepository.saveSkip(gameId, round);
			}
		}
		JsonNode reopened = objectMapper.readTree(mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(reopened).isEqualTo(result);
	}

	private GeneratedMatchGame fixedInitialTiers() {
		String zoneId = candidateRepository.findActiveZones().stream()
			.filter(zone -> zone.activeComplexCount() >= 5)
			.findFirst().orElseThrow().zoneId();
		GeneratedMatchGame generated = generator.generateForZone(zoneId);
		List<Matchup> matchups = generated.matchups().stream()
			.map(matchup -> new Matchup(matchup.type(),
				withInitialTier(matchup.left(), "1.0"),
				withInitialTier(matchup.right(), "3.0")))
			.toList();
		return new GeneratedMatchGame(generated.baseZoneId(),
			generated.tierRangeUsed(), matchups);
	}

	private static MatchCard withInitialTier(MatchCard card, String tier) {
		return new MatchCard(card.complexId(), card.name(), card.cityName(), card.zoneName(),
			card.zoneTier(), card.households(), card.approvalYear(), card.representativeSale(),
			card.zoneId(), card.regionCode(), new BigDecimal(tier));
	}
}
