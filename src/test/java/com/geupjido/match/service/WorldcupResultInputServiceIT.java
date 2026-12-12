package com.geupjido.match.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.geupjido.match.model.GeneratedMatchGame;
import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.WorldcupGameMode;
import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.repository.MatchCandidateRepository;
import com.geupjido.match.repository.WorldcupGameRepository;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class WorldcupResultInputServiceIT {

	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");

	@Autowired
	private MatchCandidateRepository candidateRepository;

	@Autowired
	private MatchGenerationService generator;

	@Autowired
	private WorldcupGameRepository gameRepository;

	@Autowired
	private WorldcupResultInputService inputService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void 한국_날짜의_일반_게임만_시작_순서로_읽고_확정한_판에_하루_번호를_붙인다() {
		String zoneId = eligibleZoneId();
		GeneratedMatchGame general = generator.generateForZone(zoneId);
		GeneratedMatchGame zone = generator.generateWithinZone(zoneId);
		UUID anonymousId = UUID.randomUUID();
		LocalDate date = LocalDate.now(KOREA_TIME);
		Instant from = date.atStartOfDay(KOREA_TIME).toInstant();
		Instant to = date.plusDays(1).atStartOfDay(KOREA_TIME).toInstant();

		long later = gameRepository.save(anonymousId, general, from.plusSeconds(3600)).id();
		long earlier = gameRepository.save(anonymousId, general, from).id();
		long yesterday = gameRepository.save(anonymousId, general, from.minusSeconds(1)).id();
		long tomorrow = gameRepository.save(anonymousId, general, to).id();
		long zoneGame = gameRepository.save(anonymousId, zone, from,
			WorldcupGameMode.ZONE_COMPLEX).id();
		long anotherVisitor = gameRepository.save(UUID.randomUUID(), general, from).id();

		vote(earlier, general, 1);
		gameRepository.saveSkip(earlier, 2);
		vote(earlier, general, 3);
		gameRepository.saveSkip(later, 1);
		vote(later, general, 2);
		for (long excluded : List.of(yesterday, tomorrow, zoneGame, anotherVisitor)) {
			gameRepository.saveSkip(excluded, 1);
		}

		List<WorldcupResultInputRound> rounds = inputService.loadForDay(anonymousId, date);
		assertThat(rounds).extracting(WorldcupResultInputRound::dailyRoundNumber)
			.containsExactly(1, 2, 3, 11, 12);
		assertThat(rounds).extracting(WorldcupResultInputRound::gameId)
			.containsExactly(earlier, earlier, earlier, later, later);
		assertThat(rounds).extracting(WorldcupResultInputRound::decision)
			.containsExactly(
				WorldcupResultInputRound.Decision.SELECTED,
				WorldcupResultInputRound.Decision.SKIPPED,
				WorldcupResultInputRound.Decision.SELECTED,
				WorldcupResultInputRound.Decision.SKIPPED,
				WorldcupResultInputRound.Decision.SELECTED
			);
		assertThat(rounds.get(0).selectedComplexId())
			.isEqualTo(general.matchups().getFirst().left().complexId());
		assertThat(rounds.get(1).selectedComplexId()).isNull();
		assertThat(rounds.get(0).decidedAt()).isNotNull();
		assertThat(rounds.get(1).decidedAt()).isNotNull();
		assertThat(rounds.get(0).matchup()).isEqualTo(general.matchups().getFirst());
		assertThat(inputService.loadForDay(UUID.randomUUID(), date)).isEmpty();
	}

	@Test
	void 현재_급지와_가격이_바뀌어도_저장된_카드를_읽고_이전_JSON_누락값은_추정하지_않는다()
		throws Exception {
		GeneratedMatchGame general = generator.generateForZone(eligibleZoneId());
		MatchCard original = general.matchups().getFirst().left();
		UUID anonymousId = UUID.randomUUID();
		LocalDate date = LocalDate.now(KOREA_TIME);
		long gameId = gameRepository.save(anonymousId, general,
			date.atStartOfDay(KOREA_TIME).toInstant()).id();
		vote(gameId, general, 1);
		BigDecimal changedTier = original.initialTier().compareTo(new BigDecimal("1.0")) == 0
			? new BigDecimal("2.0") : new BigDecimal("1.0");
		jdbcTemplate.update("UPDATE zone SET tier = ?, initial_tier = ? WHERE id = ?",
			changedTier, changedTier, original.zoneId());
		jdbcTemplate.update("UPDATE complex SET price = price + 1000, households = households + 1 "
			+ "WHERE id = ?", original.complexId());

		WorldcupResultInputRound persisted = inputService.loadForDay(anonymousId, date).getFirst();
		assertThat(persisted.matchup().left()).isEqualTo(original);
		assertThat(jdbcTemplate.queryForObject("SELECT price FROM complex WHERE id = ?",
			Integer.class, original.complexId()))
			.isNotEqualTo(original.representativeSale().priceTenThousandWon());

		String stored = jdbcTemplate.queryForObject(
			"SELECT matchups::text FROM worldcup_game WHERE id = ?", String.class, gameId);
		JsonNode matchups = objectMapper.readTree(stored);
		for (JsonNode matchup : matchups) {
			for (String side : List.of("left", "right")) {
				((ObjectNode) matchup.path(side))
					.remove(List.of("zoneId", "regionCode", "initialTier"));
			}
		}
		jdbcTemplate.update("UPDATE worldcup_game SET matchups = CAST(? AS jsonb) WHERE id = ?",
			objectMapper.writeValueAsString(matchups), gameId);

		WorldcupResultInputRound oldFormat = inputService.loadForDay(anonymousId, date).getFirst();
		assertThat(oldFormat.matchup().left().initialTier()).isNull();
		assertThat(oldFormat.matchup().left().zoneId()).isNull();
		assertThat(oldFormat.matchup().left().regionCode()).isNull();
		assertThat(oldFormat.matchup().left().zoneTier()).isEqualTo(original.zoneTier());
		assertThat(oldFormat.matchup().left().representativeSale().exclusiveAreaSquareMeters())
			.isEqualByComparingTo(original.representativeSale().exclusiveAreaSquareMeters());
		assertThat(oldFormat.matchup().left().representativeSale().priceTenThousandWon())
			.isEqualTo(original.representativeSale().priceTenThousandWon());
		assertThat(oldFormat.matchup().left().representativeSale().contractDate())
			.isEqualTo(original.representativeSale().contractDate());
	}

	private String eligibleZoneId() {
		return candidateRepository.findActiveZones().stream()
			.filter(zone -> zone.activeComplexCount() >= 5)
			.findFirst().orElseThrow().zoneId();
	}

	private void vote(long gameId, GeneratedMatchGame game, int roundNumber) {
		var matchup = game.matchups().get(roundNumber - 1);
		gameRepository.saveVote(gameId, roundNumber,
			matchup.left().complexId(), matchup.right().complexId(), matchup.left().complexId());
	}
}
