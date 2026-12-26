package com.geupjido.match.e2e.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** E2E 전용 DB에서 공개 시드 외의 테스트 상태만 변경한다. */
@Repository
@Profile("e2e")
public class E2eControlRepository {

	private final JdbcTemplate jdbc;
	private final NamedParameterJdbcTemplate namedJdbc;

	public E2eControlRepository(JdbcTemplate jdbc,
		NamedParameterJdbcTemplate namedJdbc) {
		this.jdbc = jdbc;
		this.namedJdbc = namedJdbc;
	}

	public void requireIsolatedDatabase() {
		String name = jdbc.queryForObject("SELECT current_database()", String.class);
		if (!"geupjido_e2e".equals(name)) {
			throw new IllegalStateException("E2E 제어 API는 geupjido_e2e DB에서만 실행합니다.");
		}
	}

	public void reset() {
		requireIsolatedDatabase();
		jdbc.execute("""
			TRUNCATE TABLE worldcup_vote, worldcup_skip, worldcup_game,
			    worldcup_latest_sixty_round_result, worldcup_zone_vote_status, weekly_report_zone_snapshot,
			    weekly_report_attempt_failure, weekly_report RESTART IDENTITY
			""");
		jdbc.update("""
			UPDATE zone SET tier = initial_tier, score = NULL, rank = NULL,
			    ranking_basis = 'INITIAL', previous_published_tier = NULL,
			    tier_updated_at = NULL
			WHERE id LIKE 'e2e-%'
			""");
		jdbc.update("""
			UPDATE complex SET score = NULL, zone_rank = NULL, vote_initial_rating = NULL
			WHERE id LIKE 'e2e-%'
			""");
		jdbc.update("""
			UPDATE worldcup_rating_publication
			SET last_completed_at = NULL, previous_completed_at = NULL,
			    valid_vote_count = 0, participant_count = 0
			WHERE id = 1
			""");
	}

	public int fixtureZoneCount() {
		return jdbc.queryForObject("SELECT count(*) FROM zone WHERE id LIKE 'e2e-%'",
			Integer.class);
	}

	public int fixtureComplexCount() {
		return jdbc.queryForObject("SELECT count(*) FROM complex WHERE id LIKE 'e2e-%'",
			Integer.class);
	}

	public void deleteVisitorGames(UUID visitorId) {
		requireIsolatedDatabase();
		deleteGamesForVisitors(List.of(visitorId));
	}

	public void deleteGamesForVisitors(List<UUID> visitorIds) {
		requireIsolatedDatabase();
		if (visitorIds.isEmpty()) {
			return;
		}
		var parameters = new MapSqlParameterSource("visitorIds", visitorIds);
		String games = "SELECT id FROM worldcup_game WHERE anonymous_id IN (:visitorIds)";
		namedJdbc.update("DELETE FROM worldcup_vote WHERE game_id IN (" + games + ")", parameters);
		namedJdbc.update("DELETE FROM worldcup_skip WHERE game_id IN (" + games + ")", parameters);
		namedJdbc.update("DELETE FROM worldcup_game WHERE anonymous_id IN (:visitorIds)", parameters);
		namedJdbc.update("DELETE FROM worldcup_latest_sixty_round_result WHERE anonymous_id IN (:visitorIds)",
			parameters);
	}

	public long countPairVotes(String firstComplexId, String secondComplexId) {
		return jdbc.queryForObject("""
			SELECT count(*) FROM worldcup_vote
			WHERE LEAST(left_complex_id, right_complex_id) = ?
			  AND GREATEST(left_complex_id, right_complex_id) = ?
			""", Long.class, firstComplexId, secondComplexId);
	}

	public boolean fixtureZoneExists(String zoneId) {
		return jdbc.queryForObject(
			"SELECT count(*) FROM zone WHERE id = ? AND id LIKE 'e2e-%'",
			Integer.class, zoneId) == 1;
	}

	public void replacePublication(String zoneId, boolean published, BigDecimal tier,
		int validVotes, int participants, int crossZoneVotes, Instant completedAt) {
		requireIsolatedDatabase();
		jdbc.update("""
			UPDATE zone SET tier = initial_tier, score = NULL, rank = NULL,
			    ranking_basis = 'INITIAL', previous_published_tier = NULL,
			    tier_updated_at = NULL
			WHERE id LIKE 'e2e-%'
			""");
		jdbc.update("""
			UPDATE complex SET score = NULL, zone_rank = NULL, vote_initial_rating = NULL
			WHERE id LIKE 'e2e-%'
			""");
		jdbc.update("DELETE FROM worldcup_zone_vote_status");
		if (published) {
			jdbc.update("""
				UPDATE zone SET tier = ?, ranking_basis = 'VOTE',
				    previous_published_tier = initial_tier, tier_updated_at = ?
				WHERE id = ?
				""", tier, LocalDateTime.ofInstant(completedAt, ZoneOffset.UTC), zoneId);
		}
		jdbc.update("""
			INSERT INTO worldcup_zone_vote_status
			    (zone_id, valid_vote_count, participant_count, cross_zone_vote_count)
			VALUES (?, ?, ?, ?)
			""", zoneId, validVotes, participants, crossZoneVotes);
		jdbc.update("""
			UPDATE worldcup_rating_publication
			SET last_completed_at = ?, previous_completed_at = NULL,
			    valid_vote_count = ?, participant_count = ?
			WHERE id = 1
			""", OffsetDateTime.ofInstant(completedAt, ZoneOffset.UTC), validVotes, participants);
	}
}
