package com.geupjido.match.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupPairKey;
import com.geupjido.match.model.WorldcupPairVoteTally;
import com.geupjido.match.model.WorldcupPersonalChoice;
import com.geupjido.match.model.WorldcupPersonalChoice.Candidate;
import com.geupjido.match.repository.WorldcupPersonalHistoryRepository;
import com.geupjido.match.service.WorldcupPersonalHistory.RatioState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorldcupPersonalHistoryServiceTest {

	private final WorldcupPersonalHistoryRepository repository =
		mock(WorldcupPersonalHistoryRepository.class);
	private final WorldcupPersonalHistoryService service =
		new WorldcupPersonalHistoryService(repository);

	@Test
	void 쿠키가_없으면_DB를_읽지_않고_빈_첫_페이지를_제공한다() {
		WorldcupPersonalHistory result = service.get(null, null, 1);

		assertThat(result.page()).isEqualTo(1);
		assertThat(result.pageSize()).isEqualTo(4);
		assertThat(result.totalCount()).isZero();
		assertThat(result.totalPages()).isZero();
		assertThat(result.items()).isEmpty();
		verifyNoInteractions(repository);
	}

	@Test
	void 한_페이지_네_건과_마지막_페이지_세_건을_중복_없이_나눈다() {
		UUID anonymousId = UUID.randomUUID();
		List<WorldcupPersonalChoice> choices = List.of(
			choice("A"), choice("B"), choice("A"), choice("B"),
			choice("A"), choice("B"), choice("A"));
		WorldcupPairKey pair = WorldcupPairKey.of("A", "B");
		when(repository.findRecentChoices(anonymousId, null)).thenReturn(choices);
		when(repository.findPairTallies(List.of(pair)))
			.thenReturn(Map.of(pair, new WorldcupPairVoteTally(pair, 7, 10, 10)));

		WorldcupPersonalHistory first = service.get(anonymousId, null, 1);
		WorldcupPersonalHistory second = service.get(anonymousId, null, 2);
		WorldcupPersonalHistory empty = service.get(anonymousId, null, 3);

		assertThat(first.pageSize()).isEqualTo(4);
		assertThat(first.items()).extracting(WorldcupPersonalHistory.Entry::selectedComplexId)
			.containsExactly("A", "B", "A", "B");
		assertThat(first.totalCount()).isEqualTo(7);
		assertThat(first.totalPages()).isEqualTo(2);
		assertThat(first.items().get(0).consensus().selectedPercent()).isEqualTo(70);
		assertThat(first.items().get(1).consensus().selectedPercent()).isEqualTo(30);
		assertThat(second.items()).extracting(WorldcupPersonalHistory.Entry::selectedComplexId)
			.containsExactly("A", "B", "A");
		assertThat(empty.items()).isEmpty();
		assertThat(empty.totalCount()).isEqualTo(7);
		assertThat(empty.totalPages()).isEqualTo(2);
		verify(repository, times(2)).findPairTallies(List.of(pair));
	}

	@Test
	void 서로_다른_방문자_열_명_전에는_비율과_표_수를_숨긴다() {
		UUID anonymousId = UUID.randomUUID();
		WorldcupPairKey pair = WorldcupPairKey.of("A", "B");
		when(repository.findRecentChoices(anonymousId, "zone-a"))
			.thenReturn(List.of(choice("A")));
		when(repository.findPairTallies(List.of(pair)))
			.thenReturn(Map.of(pair, new WorldcupPairVoteTally(pair, 9, 11, 9)));

		WorldcupPersonalHistory result = service.get(anonymousId, "zone-a", 1);

		assertThat(result.items().get(0).consensus().state()).isEqualTo(RatioState.COLLECTING);
		assertThat(result.items().get(0).consensus().selectedPercent()).isNull();
		assertThat(result.items().get(0).consensus().validVoteCount()).isNull();
		verify(repository).findRecentChoices(anonymousId, "zone-a");
	}

	@Test
	void 유효표_수는_방문자_수가_아닌_날짜별_첫_표의_합이다() {
		UUID anonymousId = UUID.randomUUID();
		WorldcupPairKey pair = WorldcupPairKey.of("A", "B");
		when(repository.findRecentChoices(anonymousId, null))
			.thenReturn(List.of(choice("A")));
		when(repository.findPairTallies(List.of(pair)))
			.thenReturn(Map.of(pair, new WorldcupPairVoteTally(pair, 9, 11, 10)));

		WorldcupPersonalHistory result = service.get(anonymousId, null, 1);

		assertThat(result.items().get(0).consensus().state()).isEqualTo(RatioState.VISIBLE);
		assertThat(result.items().get(0).consensus().selectedPercent()).isEqualTo(82);
		assertThat(result.items().get(0).consensus().validVoteCount()).isEqualTo(11);
	}

	@Test
	void 잘못된_페이지와_빈_권역_ID는_거절한다() {
		assertThatThrownBy(() -> service.get(null, null, 0))
			.isInstanceOf(WorldcupPersonalHistoryInvalidRequestException.class);
		assertThatThrownBy(() -> service.get(null, " ", 1))
			.isInstanceOf(WorldcupPersonalHistoryInvalidRequestException.class);
	}

	private static WorldcupPersonalChoice choice(String selected) {
		return new WorldcupPersonalChoice(Instant.parse("2026-12-12T00:00:00Z"),
			MatchType.CROSS_ZONE,
			new Candidate("A", "A단지", "zone-a", "A권역", "A구"),
			new Candidate("B", "B단지", "zone-b", "B권역", "B구"), selected);
	}
}
