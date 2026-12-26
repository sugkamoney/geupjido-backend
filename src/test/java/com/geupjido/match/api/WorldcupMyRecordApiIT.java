package com.geupjido.match.api;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.geupjido.map.service.NextScheduledAtProvider;
import com.geupjido.match.model.GeneratedMatchGame;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class WorldcupMyRecordApiIT {

	private static final String PATH = "/api/v1/worldcup/me";
	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
	private static final Instant NOW = Instant.parse("2026-12-26T07:00:00Z");
	private static final Instant NEXT_SCHEDULED_AT = Instant.parse("2026-12-26T09:00:00Z");

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private MatchCandidateRepository candidateRepository;
	@Autowired private MatchGenerationService generator;
	@Autowired private WorldcupGameRepository gameRepository;
	@Autowired private WorldcupSixtyRoundResultRepository resultRepository;

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedSummaryConfig {
		@Bean
		@Primary
		Clock myRecordTestClock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}

		@Bean
		@Primary
		NextScheduledAtProvider myRecordTestSchedule() {
			return () -> NEXT_SCHEDULED_AT;
		}
	}

	@Test
	void 일반_월드컵_선택과_넘김을_누적하고_마지막_결과_날짜를_조회한다() throws Exception {
		UUID anonymousId = UUID.fromString("00000000-0000-4000-8000-00000000179a");
		Cookie cookie = cookie(anonymousId);
		String zoneId = candidateRepository.findActiveZones().stream()
			.filter(zone -> zone.activeComplexCount() >= 5)
			.findFirst().orElseThrow().zoneId();
		GeneratedMatchGame game = generator.generateForZone(zoneId);

		Instant yesterdayStart = startOf(TODAY.minusDays(1));
		Instant twoDaysAgoStart = startOf(TODAY.minusDays(2));
		for (int index = 0; index < 6; index++) {
			saveGame(anonymousId, game, twoDaysAgoStart.plusSeconds(index), 1, 9, WorldcupGameMode.GENERAL);
			saveGame(anonymousId, game, yesterdayStart.plusSeconds(index), 1, 9, WorldcupGameMode.GENERAL);
		}
		for (int index = 0; index < 5; index++) {
			saveGame(anonymousId, game, startOf(TODAY).plusSeconds(index), 3, 7, WorldcupGameMode.GENERAL);
		}
		saveGame(anonymousId, game, startOf(TODAY).plusSeconds(5), 2, 7, WorldcupGameMode.GENERAL);
		saveGame(anonymousId, generator.generateWithinZone(zoneId), NOW, 5, 5, WorldcupGameMode.ZONE_COMPLEX);

		UUID otherVisitor = UUID.randomUUID();
		saveGame(otherVisitor, game, NOW, 2, 1, WorldcupGameMode.GENERAL);

		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
			.andExpect(jsonPath("$.displayName").value("익명의 대나무"))
			.andExpect(jsonPath("$.displayNumber").value("0234"))
			.andExpect(jsonPath("$.totalCompletedRounds").value(179))
			.andExpect(jsonPath("$.todayCompletedRounds").value(59))
			.andExpect(jsonPath("$.todayRemainingRounds").value(1))
			.andExpect(jsonPath("$.nextScheduledAt").value(NEXT_SCHEDULED_AT.toString()))
			.andExpect(jsonPath("$.latestSixtyRoundResultDate").value(TODAY.minusDays(1).toString()));
		assertThat(resultRepository.findLatest(anonymousId)).isEmpty();

		mockMvc.perform(get(PATH).cookie(cookie(otherVisitor)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalCompletedRounds").value(3))
			.andExpect(jsonPath("$.todayCompletedRounds").value(3))
			.andExpect(jsonPath("$.todayRemainingRounds").value(57))
			.andExpect(jsonPath("$.latestSixtyRoundResultDate").value(nullValue()));

		mockMvc.perform(put("/api/v1/worldcup/games/current/rounds/10/skip").cookie(cookie))
			.andExpect(status().isOk());
		mockMvc.perform(get(PATH).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.displayName").value("익명의 대나무"))
			.andExpect(jsonPath("$.displayNumber").value("0234"))
			.andExpect(jsonPath("$.totalCompletedRounds").value(180))
			.andExpect(jsonPath("$.todayCompletedRounds").value(60))
			.andExpect(jsonPath("$.todayRemainingRounds").value(0))
			.andExpect(jsonPath("$.latestSixtyRoundResultDate").value(TODAY.toString()));
		assertThat(resultRepository.findLatest(anonymousId).orElseThrow().date()).isEqualTo(TODAY);
	}

	@Test
	void 첫_방문에도_오늘의_남은_판과_다음_반영_시각을_안내한다() throws Exception {
		mockMvc.perform(get(PATH))
			.andExpect(status().isOk())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
			.andExpect(jsonPath("$.displayName").value(nullValue()))
			.andExpect(jsonPath("$.displayNumber").value(nullValue()))
			.andExpect(jsonPath("$.totalCompletedRounds").value(0))
			.andExpect(jsonPath("$.todayCompletedRounds").value(0))
			.andExpect(jsonPath("$.todayRemainingRounds").value(60))
			.andExpect(jsonPath("$.nextScheduledAt").value(NEXT_SCHEDULED_AT.toString()))
			.andExpect(jsonPath("$.latestSixtyRoundResultDate").value(nullValue()));
	}

	@Test
	void OpenAPI에_내_기록_요약_경로가_포함된다() throws Exception {
		var result = mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse();
		var paths = objectMapper.readTree(result.getContentAsString()).path("paths");
		assertThat(paths.path(PATH).path("get").path("responses").has("200")).isTrue();
	}

	private void saveGame(UUID anonymousId, GeneratedMatchGame game, Instant startedAt,
		int selections, int skips, WorldcupGameMode mode) {
		long gameId = gameRepository.save(anonymousId, game, startedAt, mode).id();
		for (int number = 1; number <= selections; number++) {
			Matchup matchup = game.matchups().get(number - 1);
			gameRepository.saveVote(gameId, number, matchup.left().complexId(),
				matchup.right().complexId(), matchup.left().complexId());
		}
		for (int number = selections + 1; number <= selections + skips; number++) {
			gameRepository.saveSkip(gameId, number);
		}
		if (selections + skips == 10) {
			gameRepository.complete(gameId);
		}
	}

	private static Instant startOf(LocalDate date) {
		return date.atStartOfDay(KOREA_TIME).toInstant();
	}

	private static Cookie cookie(UUID anonymousId) {
		return new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
	}
}
