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
class WorldcupSixtyRoundResultApiIT {

	private static final String PATH = "/api/v1/worldcup/results/60";
	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private MatchCandidateRepository candidateRepository;
	@Autowired private MatchGenerationService generator;
	@Autowired private WorldcupGameRepository gameRepository;
	@Autowired private JdbcTemplate jdbcTemplate;

	@Test
	void OpenAPI에_60판_결과_경로가_포함된다() throws Exception {
		JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		assertThat(docs.path("paths").has(PATH)).isTrue();
	}

	@Test
	void 쉰아홉_판은_미완료이고_예순_판_완료_후에는_저장된_카드로_같은_결과를_재조회한다()
		throws Exception {
		UUID anonymousId = UUID.randomUUID();
		Cookie cookie = new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
		Instant dayStart = LocalDate.now(KOREA_TIME).atStartOfDay(KOREA_TIME).toInstant();
		GeneratedMatchGame game = fixedGame();
		Matchup matchup = game.matchups().get(0);
		long lastGameId = 0;
		for (int gameIndex = 0; gameIndex < 6; gameIndex++) {
			long gameId = gameRepository.save(anonymousId, game,
				dayStart.plusSeconds(gameIndex + 1)).id();
			lastGameId = gameId;
			for (int number = 1; number <= (gameIndex == 5 ? 9 : 10); number++) {
				if (gameIndex == 0) {
					gameRepository.saveVote(gameId, number, matchup.left().complexId(),
						matchup.right().complexId(), matchup.left().complexId());
				} else {
					gameRepository.saveSkip(gameId, number);
				}
			}
		}
		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));

		gameRepository.saveSkip(lastGameId, 10);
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
