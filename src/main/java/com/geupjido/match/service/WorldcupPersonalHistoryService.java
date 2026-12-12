package com.geupjido.match.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.WorldcupPairKey;
import com.geupjido.match.model.WorldcupPairVoteTally;
import com.geupjido.match.model.WorldcupPersonalChoice;
import com.geupjido.match.repository.WorldcupPersonalHistoryRepository;
import com.geupjido.match.service.WorldcupPersonalHistory.Consensus;
import com.geupjido.match.service.WorldcupPersonalHistory.Entry;
import com.geupjido.match.service.WorldcupPersonalHistory.RatioState;

@Service
public class WorldcupPersonalHistoryService {

	private static final int PAGE_SIZE = 3;
	private static final int MIN_VISIBLE_VISITORS = 10;

	private final WorldcupPersonalHistoryRepository repository;

	public WorldcupPersonalHistoryService(WorldcupPersonalHistoryRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public WorldcupPersonalHistory get(UUID anonymousId, String zoneId, int page) {
		if (page < 1 || (zoneId != null && zoneId.isBlank())) {
			throw new WorldcupPersonalHistoryInvalidRequestException();
		}
		if (anonymousId == null) {
			return new WorldcupPersonalHistory(page, PAGE_SIZE, 0, 0, List.of());
		}

		List<WorldcupPersonalChoice> recent = repository.findRecentChoices(anonymousId, zoneId);
		int totalCount = recent.size();
		int totalPages = (totalCount + PAGE_SIZE - 1) / PAGE_SIZE;
		long from = (long) (page - 1) * PAGE_SIZE;
		if (from >= totalCount) {
			return new WorldcupPersonalHistory(page, PAGE_SIZE, totalCount, totalPages, List.of());
		}
		List<WorldcupPersonalChoice> pageChoices = recent.subList((int) from,
			Math.min(totalCount, (int) from + PAGE_SIZE));
		List<WorldcupPairKey> pairs = pageChoices.stream().map(WorldcupPersonalChoice::pair)
			.distinct().toList();
		Map<WorldcupPairKey, WorldcupPairVoteTally> tallies = repository.findPairTallies(pairs);
		List<Entry> items = pageChoices.stream().map(choice -> new Entry(
			choice.selectedAt(), choice.matchType(), choice.left(), choice.right(),
			choice.selectedComplexId(), consensus(choice, tallies.get(choice.pair())))).toList();
		return new WorldcupPersonalHistory(page, PAGE_SIZE, totalCount, totalPages, items);
	}

	private static Consensus consensus(WorldcupPersonalChoice choice,
		WorldcupPairVoteTally tally) {
		if (tally == null || tally.distinctVisitors() < MIN_VISIBLE_VISITORS) {
			return new Consensus(RatioState.COLLECTING, null, null);
		}
		long selectedVotes = choice.selectedComplexId().equals(tally.pair().firstComplexId())
			? tally.firstVotes() : tally.totalVotes() - tally.firstVotes();
		int selectedPercent = BigDecimal.valueOf(selectedVotes)
			.multiply(BigDecimal.valueOf(100))
			.divide(BigDecimal.valueOf(tally.totalVotes()), 0, RoundingMode.HALF_UP)
			.intValueExact();
		return new Consensus(RatioState.VISIBLE, selectedPercent, tally.totalVotes());
	}
}
