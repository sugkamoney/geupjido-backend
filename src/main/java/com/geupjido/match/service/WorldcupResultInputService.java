package com.geupjido.match.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.RecordedSkip;
import com.geupjido.match.model.RecordedVote;
import com.geupjido.match.model.WorldcupGameState;
import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.repository.WorldcupGameRepository;

@Service
public class WorldcupResultInputService {

	private static final ZoneId KOREA_TIME = ZoneId.of("Asia/Seoul");
	private final WorldcupGameRepository gameRepository;

	public WorldcupResultInputService(WorldcupGameRepository gameRepository) {
		this.gameRepository = gameRepository;
	}

	/** 선택·넘김이 확정된 일반 월드컵 판만 한국 날짜와 게임 시작 순서대로 읽는다. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public List<WorldcupResultInputRound> loadForDay(UUID anonymousId, LocalDate date) {
		Objects.requireNonNull(anonymousId);
		Objects.requireNonNull(date);
		Instant from = date.atStartOfDay(KOREA_TIME).toInstant();
		Instant to = date.plusDays(1).atStartOfDay(KOREA_TIME).toInstant();
		List<WorldcupGameState> games = gameRepository.findGeneralGames(anonymousId, from, to);
		List<WorldcupResultInputRound> rounds = new ArrayList<>();
		int offset = 0;
		for (WorldcupGameState game : games) {
			appendDecidedRounds(rounds, game, offset);
			offset += game.game().matchups().size();
		}
		return List.copyOf(rounds);
	}

	private void appendDecidedRounds(List<WorldcupResultInputRound> rounds,
		WorldcupGameState game, int offset) {
		Map<Integer, RecordedVote> votes = new HashMap<>();
		for (RecordedVote vote : game.votes()) {
			votes.put(vote.roundNumber(), vote);
		}
		Map<Integer, RecordedSkip> skips = new HashMap<>();
		for (RecordedSkip skip : game.skips()) {
			skips.put(skip.roundNumber(), skip);
		}
		for (int roundNumber = 1; roundNumber <= game.game().matchups().size(); roundNumber++) {
			RecordedVote vote = votes.get(roundNumber);
			RecordedSkip skip = skips.get(roundNumber);
			if (vote != null && skip != null) {
				throw new IllegalStateException("한 월드컵 판에 선택과 건너뛰기가 함께 저장돼 있습니다.");
			}
			if (vote != null) {
				rounds.add(new WorldcupResultInputRound(
					offset + roundNumber, game.id(), roundNumber,
					game.game().matchups().get(roundNumber - 1),
					WorldcupResultInputRound.Decision.SELECTED,
					vote.selectedComplexId(), vote.selectedAt()
				));
			} else if (skip != null) {
				rounds.add(new WorldcupResultInputRound(
					offset + roundNumber, game.id(), roundNumber,
					game.game().matchups().get(roundNumber - 1),
					WorldcupResultInputRound.Decision.SKIPPED,
					null, skip.skippedAt()
				));
			}
		}
	}
}
