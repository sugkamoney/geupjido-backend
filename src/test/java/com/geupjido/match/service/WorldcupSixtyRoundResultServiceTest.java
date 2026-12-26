package com.geupjido.match.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.Matchup;
import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.match.repository.WorldcupSixtyRoundResultRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorldcupSixtyRoundResultServiceTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 12);
	private final WorldcupDailyGameLimit dailyGameLimit = mock(WorldcupDailyGameLimit.class);
	private final WorldcupResultInputService inputService = mock(WorldcupResultInputService.class);
	private final WorldcupSixtyRoundCalculator calculator = mock(WorldcupSixtyRoundCalculator.class);
	private final WorldcupSixtyRoundResultService service =
		new WorldcupSixtyRoundResultService(dailyGameLimit, inputService, calculator,
			mock(WorldcupGameRepository.class), mock(WorldcupSixtyRoundResultRepository.class));

	@Test
	void 쉰아홉_판까지만_확정되면_결과를_만들지_않는다() {
		UUID anonymousId = UUID.randomUUID();
		givenDayAndRounds(anonymousId, decidedRounds(59));

		assertThatThrownBy(() -> service.getToday(anonymousId))
			.isInstanceOf(WorldcupSixtyRoundResultNotReadyException.class);
		verifyNoInteractions(calculator);
	}

	@Test
	void 한국_날짜의_첫_예순_판을_계산기로_전달한다() {
		UUID anonymousId = UUID.randomUUID();
		List<WorldcupResultInputRound> rounds = decidedRounds(60);
		givenDayAndRounds(anonymousId, rounds);
		WorldcupSixtyRoundResult expected = new WorldcupSixtyRoundResult(
			0, 60, null, null, "오늘은 유형을 계산할 만한 선택이 없어요",
			false, List.of(), List.of());
		when(calculator.calculate(rounds)).thenReturn(expected);

		WorldcupSixtyRoundResult.Dated result = service.getToday(anonymousId);

		assertThat(result.date()).isEqualTo(DATE);
		assertThat(result.result()).isSameAs(expected);
		verify(calculator).calculate(rounds);
		verify(inputService).loadForDay(anonymousId, DATE);
	}

	private void givenDayAndRounds(UUID anonymousId, List<WorldcupResultInputRound> rounds) {
		when(dailyGameLimit.currentDay()).thenReturn(new WorldcupDailyGameLimit.Day(
			DATE, Instant.parse("2026-12-11T15:00:00Z"),
			Instant.parse("2026-12-12T15:00:00Z")));
		when(inputService.loadForDay(anonymousId, DATE)).thenReturn(rounds);
	}

	private static List<WorldcupResultInputRound> decidedRounds(int count) {
		MatchCard card = new MatchCard("A", "A", "서울", "권역",
			new BigDecimal("2.0"), 1000, 2020,
			new MatchCard.RepresentativeSale(new BigDecimal("84"), 100000, DATE),
			"zone", "seoul", new BigDecimal("2.0"));
		Matchup matchup = new Matchup(MatchType.WITHIN_ZONE, card, card);
		List<WorldcupResultInputRound> rounds = new ArrayList<>();
		for (int number = 1; number <= count; number++) {
			rounds.add(new WorldcupResultInputRound(number, (number - 1) / 10 + 1,
				(number - 1) % 10 + 1, matchup,
				WorldcupResultInputRound.Decision.SKIPPED, null,
				Instant.parse("2026-12-12T00:00:00Z")));
		}
		return rounds;
	}
}
