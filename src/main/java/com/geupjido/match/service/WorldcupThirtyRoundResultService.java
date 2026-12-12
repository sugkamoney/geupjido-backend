package com.geupjido.match.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.WorldcupResultInputRound;

@Service
public class WorldcupThirtyRoundResultService {

	private static final int RESULT_ROUNDS = 30;

	private final WorldcupDailyGameLimit dailyGameLimit;
	private final WorldcupResultInputService inputService;
	private final WorldcupThirtyRoundCalculator calculator;

	public WorldcupThirtyRoundResultService(WorldcupDailyGameLimit dailyGameLimit,
		WorldcupResultInputService inputService,
		WorldcupThirtyRoundCalculator calculator) {
		this.dailyGameLimit = dailyGameLimit;
		this.inputService = inputService;
		this.calculator = calculator;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public TodayResult getToday(UUID anonymousId) {
		LocalDate date = dailyGameLimit.currentDay().date();
		List<WorldcupResultInputRound> firstThirty = inputService.loadForDay(anonymousId, date)
			.stream().filter(round -> round.dailyRoundNumber() <= RESULT_ROUNDS).toList();
		if (firstThirty.size() != RESULT_ROUNDS) {
			throw new WorldcupThirtyRoundResultNotReadyException();
		}
		return new TodayResult(date, calculator.calculate(firstThirty));
	}

	public record TodayResult(LocalDate date, WorldcupThirtyRoundResult result) {
	}
}
