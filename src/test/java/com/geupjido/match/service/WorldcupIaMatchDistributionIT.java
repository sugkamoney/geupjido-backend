package com.geupjido.match.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.repository.MatchCandidateRepository;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricState;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.PersonalityType;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@ActiveProfiles("local")
@Transactional(readOnly = true)
class WorldcupIaMatchDistributionIT {

	private static final int SESSIONS = 10;
	private static final int GAMES_PER_SESSION = 6;
	private static final Instant DECIDED_AT = Instant.parse("2026-12-12T00:00:00Z");

	@Autowired private MatchCandidateRepository candidateRepository;

	@Test
	void 실제_단지_후보로_하루_일반_월드컵의_대진과_성향_표본을_측정한다() {
		MatchGenerationService generator = new MatchGenerationService(
			candidateRepository, new Random(242));
		WorldcupSixtyRoundCalculator calculator = new WorldcupSixtyRoundCalculator();
		EnumMap<PersonalityType, List<Integer>> typeSamples = new EnumMap<>(PersonalityType.class);
		EnumMap<MetricType, Integer> readySessions = new EnumMap<>(MetricType.class);
		for (PersonalityType type : PersonalityType.values()) {
			typeSamples.put(type, new ArrayList<>());
		}
		for (MetricType metric : MetricType.values()) {
			readySessions.put(metric, 0);
		}

		int crossZoneRounds = 0;
		int withinZoneRounds = 0;
		for (int session = 0; session < SESSIONS; session++) {
			List<WorldcupResultInputRound> rounds = new ArrayList<>();
			for (int gameNumber = 1; gameNumber <= GAMES_PER_SESSION; gameNumber++) {
				var game = generator.generateFromBanner();
				assertThat(game.matchups()).hasSize(10);
				long crossInGame = game.matchups().stream()
					.filter(matchup -> matchup.type() == MatchType.CROSS_ZONE).count();
				assertThat(crossInGame).isEqualTo(6);
				crossZoneRounds += (int) crossInGame;
				withinZoneRounds += game.matchups().size() - (int) crossInGame;
				for (int index = 0; index < game.matchups().size(); index++) {
					var matchup = game.matchups().get(index);
					assertThat(List.of(matchup.left().zoneId(), matchup.right().zoneId()))
						.contains(game.baseZoneId());
					rounds.add(new WorldcupResultInputRound(rounds.size() + 1, gameNumber,
						index + 1, matchup, WorldcupResultInputRound.Decision.SELECTED,
						matchup.left().complexId(), DECIDED_AT));
				}
			}
			var result = calculator.calculate(rounds);
			assertThat(result.types()).hasSize(6);
			assertThat(result.metrics()).hasSize(4);
			for (var type : result.types()) {
				typeSamples.get(type.type()).add(type.eligibleRounds());
				assertThat(type.eligibleRounds()).isBetween(0,
					type.type() == PersonalityType.NEW_BUILD
						|| type.type() == PersonalityType.LARGE_COMPLEX
						|| type.type() == PersonalityType.HIDDEN_VALUE ? 24 : 36);
			}
			for (var metric : result.metrics()) {
				if (metric.state() == MetricState.READY) {
					readySessions.merge(metric.metric(), 1, Integer::sum);
				}
			}
		}

		assertThat(crossZoneRounds).isEqualTo(SESSIONS * 36);
		assertThat(withinZoneRounds).isEqualTo(SESSIONS * 24);
		System.out.printf("IA-09 표본: %d명 분량, 일반 게임 %d개, 권역 간 %d판, 같은 권역 %d판%n",
			SESSIONS, SESSIONS * GAMES_PER_SESSION, crossZoneRounds, withinZoneRounds);
		for (var entry : typeSamples.entrySet()) {
			List<Integer> samples = entry.getValue();
			System.out.printf("IA-09 유형 %s: 대상 합계 %d판, 하루 최소 %d판, 최대 %d판, 대상 0판 %d회%n",
				entry.getKey(), samples.stream().mapToInt(Integer::intValue).sum(),
				samples.stream().mapToInt(Integer::intValue).min().orElseThrow(),
				samples.stream().mapToInt(Integer::intValue).max().orElseThrow(),
				samples.stream().filter(count -> count == 0).count());
		}
		for (var entry : readySessions.entrySet()) {
			System.out.printf("IA-09 지표 %s: 최소 표본 충족 %d/%d회%n",
				entry.getKey(), entry.getValue(), SESSIONS);
		}
	}
}
