package com.geupjido.match.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.WorldcupResultInputRound;

@Service
public class WorldcupSixtyRoundResultService {

	private static final int RESULT_ROUNDS = 60;

	private final WorldcupDailyGameLimit dailyGameLimit;
	private final WorldcupResultInputService inputService;
	private final WorldcupSixtyRoundCalculator calculator;

	public WorldcupSixtyRoundResultService(WorldcupDailyGameLimit dailyGameLimit,
		WorldcupResultInputService inputService,
		WorldcupSixtyRoundCalculator calculator) {
		this.dailyGameLimit = dailyGameLimit;
		this.inputService = inputService;
		this.calculator = calculator;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public TodayResult getToday(UUID anonymousId) {
		LocalDate date = dailyGameLimit.currentDay().date();
		List<WorldcupResultInputRound> firstSixty = inputService.loadForDay(anonymousId, date)
			.stream().filter(round -> round.dailyRoundNumber() <= RESULT_ROUNDS).toList();
		if (firstSixty.size() != RESULT_ROUNDS) {
			throw new WorldcupSixtyRoundResultNotReadyException();
		}
		return new TodayResult(date, calculator.calculate(firstSixty));
	}

	public record TodayResult(LocalDate date, WorldcupSixtyRoundResult result) {
	}
}
