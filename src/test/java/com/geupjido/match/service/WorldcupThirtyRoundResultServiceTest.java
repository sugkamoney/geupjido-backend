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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorldcupThirtyRoundResultServiceTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 12);
	private final WorldcupDailyGameLimit dailyGameLimit = mock(WorldcupDailyGameLimit.class);
	private final WorldcupResultInputService inputService = mock(WorldcupResultInputService.class);
	private final WorldcupThirtyRoundCalculator calculator = mock(WorldcupThirtyRoundCalculator.class);
	private final WorldcupThirtyRoundResultService service =
		new WorldcupThirtyRoundResultService(dailyGameLimit, inputService, calculator);

	@Test
	void 오늘_확정한_판이_서른_개_미만이면_결과를_계산하지_않는다() {
		UUID anonymousId = UUID.randomUUID();
		givenDayAndRounds(anonymousId, decidedRounds(29));

		assertThatThrownBy(() -> service.getToday(anonymousId))
			.isInstanceOf(WorldcupThirtyRoundResultNotReadyException.class);
		verifyNoInteractions(calculator);
	}

	@Test
	void 예순_판까지_진행했어도_오늘_첫_서른_판만_결과에_사용한다() {
		UUID anonymousId = UUID.randomUUID();
		List<WorldcupResultInputRound> all = decidedRounds(60);
		List<WorldcupResultInputRound> firstThirty = List.copyOf(all.subList(0, 30));
		givenDayAndRounds(anonymousId, all);
		WorldcupThirtyRoundResult expected = new WorldcupThirtyRoundResult(
			0, 30, 0, 0, 0, 0, 0, 0,
			WorldcupThirtyRoundResult.State.ALL_SKIPPED, null, null, "30판을 모두 넘겼어요");
		when(calculator.calculate(firstThirty)).thenReturn(expected);

		WorldcupThirtyRoundResultService.TodayResult result = service.getToday(anonymousId);

		assertThat(result.date()).isEqualTo(DATE);
		assertThat(result.result()).isSameAs(expected);
		verify(calculator).calculate(firstThirty);
		verify(inputService).loadForDay(anonymousId, DATE);
	}

	private void givenDayAndRounds(UUID anonymousId, List<WorldcupResultInputRound> rounds) {
		when(dailyGameLimit.currentDay()).thenReturn(new WorldcupDailyGameLimit.Day(
			DATE, Instant.parse("2026-12-11T15:00:00Z"),
			Instant.parse("2026-12-12T15:00:00Z")));
		when(inputService.loadForDay(anonymousId, DATE)).thenReturn(rounds);
	}

	private static List<WorldcupResultInputRound> decidedRounds(int count) {
		Matchup matchup = new Matchup(MatchType.CROSS_ZONE,
			card("A", "zone-a"), card("B", "zone-b"));
		List<WorldcupResultInputRound> rounds = new ArrayList<>();
		for (int number = 1; number <= count; number++) {
			rounds.add(new WorldcupResultInputRound(number, (number - 1) / 10 + 1,
				(number - 1) % 10 + 1, matchup,
				WorldcupResultInputRound.Decision.SKIPPED, null,
				Instant.parse("2026-12-12T00:00:00Z")));
		}
		return rounds;
	}

	private static MatchCard card(String complexId, String zoneId) {
		return new MatchCard(complexId, complexId, "서울", zoneId,
			new BigDecimal("2.0"), 1000, 2020,
			new MatchCard.RepresentativeSale(new BigDecimal("84"), 100000, DATE),
			zoneId, "seoul", new BigDecimal("2.0"));
	}
}
