package com.geupjido.match.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.model.WorldcupTimelineItem;
import com.geupjido.match.model.WorldcupTimelineVote;
import com.geupjido.match.repository.WorldcupTimelineRepository;
import com.geupjido.user.model.AnonymousVisitorDisplay;

@Service
public class WorldcupTimelineService {

	private static final int DISPLAY_LIMIT = 20;

	private final WorldcupTimelineRepository repository;

	public WorldcupTimelineService(WorldcupTimelineRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public List<WorldcupTimelineItem> recent(String zoneId, UUID currentVisitorId) {
		String filter = zoneId == null || zoneId.isBlank() ? null : zoneId.trim();
		return repository.recentVotes(filter, DISPLAY_LIMIT).stream()
			.map(vote -> toItem(vote, currentVisitorId))
			.toList();
	}

	private WorldcupTimelineItem toItem(WorldcupTimelineVote vote, UUID currentVisitorId) {
		boolean mine = vote.anonymousId().equals(currentVisitorId);
		String displayName = mine ? "나" : AnonymousVisitorDisplay.name(vote.anonymousId());
		return new WorldcupTimelineItem(displayName, mine, vote.selectedAt(),
			vote.left(), vote.right(), vote.selectedComplexId());
	}
}
