package com.geupjido.match.e2e.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.e2e.repository.E2eControlRepository;
import com.geupjido.match.model.Matchup;
import com.geupjido.match.model.WorldcupGameState;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.match.service.WorldcupGameNotFoundException;
import com.geupjido.match.service.WorldcupGameService;
import com.geupjido.match.service.WorldcupVoteEligibilityPolicy;

/** 프로덕션 유스케이스를 호출해 E2E 상태를 만들고 전용 DB만 초기화한다. */
@Service
@Profile("e2e")
public class E2eControlService {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private static final int DAILY_ROUNDS = 60;
	private static final int MAX_PAIR_VISITORS = 100;
	private static final long MATCH_RANDOM_SEED = 246L;

	private final E2eControlRepository repository;
	private final E2eClock clock;
	private final E2eNextScheduledAtProvider nextScheduledAtProvider;
	private final Random matchRandom;
	private final WorldcupGameService gameService;
	private final WorldcupGameRepository gameRepository;

	public E2eControlService(E2eControlRepository repository, E2eClock clock,
		E2eNextScheduledAtProvider nextScheduledAtProvider,
		@Qualifier("e2eMatchRandom") Random matchRandom,
		WorldcupGameService gameService, WorldcupGameRepository gameRepository) {
		this.repository = repository;
		this.clock = clock;
		this.nextScheduledAtProvider = nextScheduledAtProvider;
		this.matchRandom = matchRandom;
		this.gameService = gameService;
		this.gameRepository = gameRepository;
	}

	@Transactional
	public ResetResult reset() {
		repository.reset();
		clock.reset();
		nextScheduledAtProvider.reset();
		matchRandom.setSeed(MATCH_RANDOM_SEED);
		return new ResetResult(clock.instant(), repository.fixtureZoneCount(),
			repository.fixtureComplexCount());
	}

	public ClockResult setClock(Instant now) {
		repository.requireIsolatedDatabase();
		if (now == null) {
			throw invalid("now는 ISO-8601 시각으로 입력해야 합니다.");
		}
		clock.set(now);
		return new ClockResult(now, LocalDate.ofInstant(now, SEOUL));
	}

	@Transactional
	public ProgressResult setProgress(UUID visitorId, Integer completedRounds) {
		repository.requireIsolatedDatabase();
		if (visitorId == null || completedRounds == null
			|| completedRounds < 0 || completedRounds > DAILY_ROUNDS) {
			throw invalid("completedRounds는 0~60 사이여야 합니다.");
		}
		repository.deleteVisitorGames(visitorId);
		int startedGames = 0;
		for (int remaining = completedRounds; remaining > 0;) {
			WorldcupGameState game = gameService.startFromBanner(visitorId).state();
			startedGames++;
			int decisions = Math.min(10, remaining);
			for (int round = 1; round <= decisions; round++) {
				String selectedId = game.game().matchups().get(round - 1).left().complexId();
				gameService.select(visitorId, round, selectedId);
			}
			remaining -= decisions;
		}
		return new ProgressResult(visitorId, LocalDate.ofInstant(clock.instant(), SEOUL),
			completedRounds, startedGames);
	}

	@Transactional
	public PairVisitorsResult setPairVisitors(UUID visitorId, Integer otherVisitorCount,
		Integer leftChoiceCount) {
		repository.requireIsolatedDatabase();
		if (visitorId == null) {
			throw new E2eControlException("E2E_GAME_NOT_FOUND", "브라우저 방문자 쿠키가 없습니다.");
		}
		if (otherVisitorCount == null || otherVisitorCount < 0
			|| otherVisitorCount > MAX_PAIR_VISITORS || leftChoiceCount == null
			|| leftChoiceCount < 0 || leftChoiceCount > otherVisitorCount) {
			throw invalid("otherVisitorCount는 0~100, leftChoiceCount는 그 이하로 입력해야 합니다.");
		}
		WorldcupGameState source;
		try {
			source = gameService.findCurrent(visitorId);
		} catch (WorldcupGameNotFoundException exception) {
			throw new E2eControlException("E2E_GAME_NOT_FOUND",
				"오늘 진행 중인 일반 월드컵 게임이 없습니다.");
		}
		Integer roundNumber = source.nextRoundNumber();
		if (roundNumber == null) {
			throw new E2eControlException("E2E_GAME_COMPLETED",
				"다음 판이 있는 게임을 먼저 시작해야 합니다.");
		}
		Matchup matchup = source.game().matchups().get(roundNumber - 1);
		String left = matchup.left().complexId();
		String right = matchup.right().complexId();
		String first = left.compareTo(right) < 0 ? left : right;
		String second = left.compareTo(right) < 0 ? right : left;
		List<UUID> fixtureVisitors = IntStream.rangeClosed(1, MAX_PAIR_VISITORS)
			.mapToObj(index -> syntheticVisitorId(first, second, index)).toList();
		repository.deleteGamesForVisitors(fixtureVisitors);
		if (repository.countPairVotes(first, second) != 0) {
			throw new E2eControlException("E2E_PAIR_HAS_VOTES",
				"이 단지 쌍에 다른 투표가 있습니다. 전체 초기화 후 다시 설정해 주세요.");
		}
		for (int index = 0; index < otherVisitorCount; index++) {
			long gameId = gameRepository.save(fixtureVisitors.get(index),
				source.game(), clock.instant()).id();
			for (int prior = 1; prior < roundNumber; prior++) {
				gameRepository.saveSkip(gameId, prior);
			}
			gameRepository.saveVote(gameId, roundNumber, left, right,
				index < leftChoiceCount ? left : right);
			if (roundNumber == 10) {
				gameRepository.complete(gameId);
			}
		}
		return new PairVisitorsResult(roundNumber, left, right,
			otherVisitorCount, leftChoiceCount);
	}

	@Transactional
	public PublicationResult setPublication(String zoneId, PublicationState state,
		BigDecimal tier, Integer validVotes, Integer participantCount,
		Integer crossZoneVotes, Instant nextScheduledAt) {
		repository.requireIsolatedDatabase();
		if (zoneId == null || !repository.fixtureZoneExists(zoneId)) {
			throw invalid("#246 시드의 zoneId를 입력해야 합니다.");
		}
		if (state == null || validVotes == null || participantCount == null
			|| crossZoneVotes == null || validVotes < 0 || participantCount < 0
			|| crossZoneVotes < 0 || participantCount > validVotes
			|| crossZoneVotes > validVotes) {
			throw invalid("state와 0 이상의 유효표·방문자·권역 간 표 수를 확인해 주세요.");
		}
		if (state == PublicationState.PUBLISHED) {
			if (tier == null || tier.compareTo(new BigDecimal("1.0")) < 0
				|| tier.compareTo(new BigDecimal("5.9")) > 0
				|| tier.stripTrailingZeros().scale() > 1
				|| validVotes < WorldcupVoteEligibilityPolicy.MIN_VOTES
				|| participantCount < WorldcupVoteEligibilityPolicy.MIN_VISITORS
				|| crossZoneVotes < WorldcupVoteEligibilityPolicy.MIN_CROSS_ZONE_VOTES) {
				throw invalid("PUBLISHED는 1.0~5.9 급지와 유효표 50·방문자 10·권역 간 20표가 필요합니다.");
			}
		} else if (tier != null) {
			throw invalid("COLLECTING에는 tier를 입력하지 않습니다.");
		}
		Instant completedAt = clock.instant();
		if (nextScheduledAt != null && !nextScheduledAt.isAfter(completedAt)) {
			throw invalid("nextScheduledAt은 현재 서버 시각 이후여야 합니다.");
		}
		repository.replacePublication(zoneId, state == PublicationState.PUBLISHED,
			tier, validVotes, participantCount, crossZoneVotes, completedAt);
		nextScheduledAtProvider.set(nextScheduledAt);
		return new PublicationResult(zoneId, state, tier, validVotes,
			participantCount, crossZoneVotes, completedAt, nextScheduledAt);
	}

	private static UUID syntheticVisitorId(String first, String second, int index) {
		return UUID.nameUUIDFromBytes(("geupjido-e2e-pair:" + first + ":" + second + ":" + index)
			.getBytes(StandardCharsets.UTF_8));
	}

	private static E2eControlException invalid(String message) {
		return new E2eControlException("E2E_INVALID_REQUEST", message);
	}

	public enum PublicationState {
		COLLECTING, PUBLISHED
	}

	public record ResetResult(Instant now, int fixtureZoneCount, int fixtureComplexCount) {
	}

	public record ClockResult(Instant now, LocalDate koreaDate) {
	}

	public record ProgressResult(UUID visitorId, LocalDate koreaDate,
		int completedRounds, int startedGames) {
	}

	public record PairVisitorsResult(int roundNumber, String leftComplexId,
		String rightComplexId, int otherVisitorCount, int leftChoiceCount) {
	}

	public record PublicationResult(String zoneId, PublicationState state,
		BigDecimal tier, int validVotes, int participantCount,
		int crossZoneVotes, Instant lastCompletedAt, Instant nextScheduledAt) {
	}
}
