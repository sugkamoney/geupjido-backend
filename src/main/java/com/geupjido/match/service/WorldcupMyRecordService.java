package com.geupjido.match.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.map.service.NextScheduledAtProvider;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.user.model.AnonymousVisitorDisplay;

@Service
public class WorldcupMyRecordService {

	private final WorldcupGameRepository gameRepository;
	private final WorldcupDailyProgressService dailyProgressService;
	private final NextScheduledAtProvider nextScheduledAtProvider;
	private final WorldcupSixtyRoundResultService sixtyRoundResultService;

	public WorldcupMyRecordService(WorldcupGameRepository gameRepository,
		WorldcupDailyProgressService dailyProgressService,
		NextScheduledAtProvider nextScheduledAtProvider,
		WorldcupSixtyRoundResultService sixtyRoundResultService) {
		this.gameRepository = gameRepository;
		this.dailyProgressService = dailyProgressService;
		this.nextScheduledAtProvider = nextScheduledAtProvider;
		this.sixtyRoundResultService = sixtyRoundResultService;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public WorldcupMyRecord get(UUID anonymousId) {
		WorldcupDailyProgress today = dailyProgressService.get(anonymousId);
		Instant nextScheduledAt = nextScheduledAtProvider.nextScheduledAt();
		if (anonymousId == null) {
			return new WorldcupMyRecord(null, null, 0, today, nextScheduledAt, null);
		}

		return new WorldcupMyRecord(
			AnonymousVisitorDisplay.name(anonymousId),
			AnonymousVisitorDisplay.number(anonymousId),
			gameRepository.countAllCompletedRounds(anonymousId),
			today,
			nextScheduledAt,
			sixtyRoundResultService.findLatestCompletedDate(anonymousId).orElse(null)
		);
	}
}
