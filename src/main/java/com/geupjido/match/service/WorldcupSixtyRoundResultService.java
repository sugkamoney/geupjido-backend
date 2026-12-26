package com.geupjido.match.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.match.repository.WorldcupGameRepository.CompletedDay;
import com.geupjido.match.repository.WorldcupSixtyRoundResultRepository;
import com.geupjido.match.service.WorldcupDailyGameLimit.Day;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Dated;

@Service
public class WorldcupSixtyRoundResultService {

	private static final int RESULT_ROUNDS = 60;

	private final WorldcupDailyGameLimit dailyGameLimit;
	private final WorldcupResultInputService inputService;
	private final WorldcupSixtyRoundCalculator calculator;
	private final WorldcupGameRepository gameRepository;
	private final WorldcupSixtyRoundResultRepository resultRepository;

	public WorldcupSixtyRoundResultService(WorldcupDailyGameLimit dailyGameLimit,
		WorldcupResultInputService inputService,
		WorldcupSixtyRoundCalculator calculator, WorldcupGameRepository gameRepository,
		WorldcupSixtyRoundResultRepository resultRepository) {
		this.dailyGameLimit = dailyGameLimit;
		this.inputService = inputService;
		this.calculator = calculator;
		this.gameRepository = gameRepository;
		this.resultRepository = resultRepository;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Dated getToday(UUID anonymousId) {
		return calculate(anonymousId, dailyGameLimit.currentDay().date());
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void saveIfDailyResultComplete(UUID anonymousId, Day day, Instant completedAt) {
		if (gameRepository.countCompletedRounds(anonymousId, day.fromInclusive(), day.toExclusive())
			== RESULT_ROUNDS) {
			resultRepository.saveLatest(anonymousId, completedAt, calculate(anonymousId, day.date()));
		}
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Dated getLatest(UUID anonymousId) {
		return resultRepository.findLatest(anonymousId).orElseGet(() -> restoreLatest(anonymousId));
	}

	@Transactional(readOnly = true)
	public Optional<LocalDate> findLatestCompletedDate(UUID anonymousId) {
		return resultRepository.findLatestDate(anonymousId)
			.or(() -> gameRepository.findLatestCompletedDay(anonymousId, RESULT_ROUNDS).map(CompletedDay::date));
	}

	private Dated restoreLatest(UUID anonymousId) {
		var completion = gameRepository.findLatestCompletedDay(anonymousId, RESULT_ROUNDS)
			.orElseThrow(() -> new WorldcupSixtyRoundResultNotFoundException("완료한 월드컵 60판 결과가 없습니다."));
		resultRepository.saveLatest(anonymousId, completion.completedAt(), calculate(anonymousId, completion.date()));
		// 복원 중 더 최근 결과가 저장됐다면 실제로 남아 있는 행을 반환한다.
		return resultRepository.findLatest(anonymousId).orElseThrow();
	}

	private Dated calculate(UUID anonymousId, LocalDate date) {
		List<WorldcupResultInputRound> firstSixty = inputService.loadForDay(anonymousId, date)
			.stream().filter(round -> round.dailyRoundNumber() <= RESULT_ROUNDS).toList();
		if (firstSixty.size() != RESULT_ROUNDS) {
			throw new WorldcupSixtyRoundResultNotReadyException();
		}
		return new Dated(date, calculator.calculate(firstSixty));
	}
}
