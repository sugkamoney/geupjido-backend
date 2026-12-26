package com.geupjido.match.repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupPairKey;
import com.geupjido.match.model.WorldcupPairVoteTally;
import com.geupjido.match.model.WorldcupPersonalChoice;
import com.geupjido.match.model.WorldcupPersonalChoice.Candidate;

@Repository
public class JdbcWorldcupPersonalHistoryRepository implements WorldcupPersonalHistoryRepository {

	private static final String RECENT_CHOICES_SQL = """
		SELECT vote.selected_at, vote.selected_complex_id,
		       vote.left_complex_id, vote.right_complex_id,
		       vote.left_zone_id, vote.right_zone_id,
		       saved.matchup ->> 'type' AS match_type,
		       saved.matchup -> 'left' ->> 'name' AS left_complex_name,
		       saved.matchup -> 'right' ->> 'name' AS right_complex_name,
		       COALESCE(saved.matchup -> 'left' ->> 'zoneName', left_zone.name)
		           AS left_zone_name,
		       COALESCE(saved.matchup -> 'right' ->> 'zoneName', right_zone.name)
		           AS right_zone_name,
		       COALESCE(NULLIF(saved.matchup -> 'left' ->> 'cityName', ''), left_city.name)
		           AS left_city_name,
		       COALESCE(NULLIF(saved.matchup -> 'right' ->> 'cityName', ''), right_city.name)
		           AS right_city_name
		FROM worldcup_game AS game
		JOIN worldcup_vote AS vote ON vote.game_id = game.id
		JOIN zone AS left_zone ON left_zone.id = vote.left_zone_id
		JOIN zone AS right_zone ON right_zone.id = vote.right_zone_id
		JOIN city AS left_city ON left_city.id = left_zone.city_id
		JOIN city AS right_city ON right_city.id = right_zone.city_id
		CROSS JOIN LATERAL (SELECT game.matchups -> (vote.round_number - 1) AS matchup) AS saved
		WHERE game.anonymous_id = :anonymousId AND game.mode = 'GENERAL'
		  AND (:zoneId IS NULL OR (
		       vote.left_zone_id <> vote.right_zone_id
		       AND saved.matchup ->> 'type' = 'CROSS_ZONE'
		       AND (vote.left_zone_id = :zoneId OR vote.right_zone_id = :zoneId)))
		ORDER BY vote.selected_at DESC, vote.game_id DESC, vote.round_number DESC
		LIMIT 100
		""";

	private static final String PAIR_TALLIES_SQL = """
		WITH requested_pairs(first_id, second_id) AS (VALUES %s),
		pair_votes AS (
		    SELECT pair.first_id, pair.second_id, game.anonymous_id,
		           vote.selected_complex_id,
		           ROW_NUMBER() OVER (
		               PARTITION BY pair.first_id, pair.second_id, game.anonymous_id,
		                            CAST(vote.selected_at AT TIME ZONE 'Asia/Seoul' AS date)
		               ORDER BY vote.selected_at, vote.game_id, vote.round_number
		           ) AS daily_order
		    FROM requested_pairs AS pair
		    JOIN worldcup_vote AS vote
		      ON LEAST(vote.left_complex_id, vote.right_complex_id) = pair.first_id
		     AND GREATEST(vote.left_complex_id, vote.right_complex_id) = pair.second_id
		    JOIN worldcup_game AS game ON game.id = vote.game_id
		)
		SELECT first_id, second_id,
		       COUNT(*) FILTER (WHERE selected_complex_id = first_id) AS first_votes,
		       COUNT(*) AS total_votes,
		       COUNT(DISTINCT anonymous_id) AS distinct_visitors
		FROM pair_votes
		WHERE daily_order = 1
		GROUP BY first_id, second_id
		""";

	private final NamedParameterJdbcTemplate jdbcTemplate;

	public JdbcWorldcupPersonalHistoryRepository(NamedParameterJdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public List<WorldcupPersonalChoice> findRecentChoices(UUID anonymousId, String zoneId) {
		return jdbcTemplate.query(RECENT_CHOICES_SQL,
			new MapSqlParameterSource()
				.addValue("anonymousId", anonymousId)
				.addValue("zoneId", zoneId, Types.VARCHAR),
			(rs, rowNum) -> new WorldcupPersonalChoice(
				rs.getObject("selected_at", OffsetDateTime.class).toInstant(),
				MatchType.valueOf(rs.getString("match_type")),
				new Candidate(rs.getString("left_complex_id"),
					rs.getString("left_complex_name"),
					rs.getString("left_zone_id"), rs.getString("left_zone_name"),
					rs.getString("left_city_name")),
				new Candidate(rs.getString("right_complex_id"),
					rs.getString("right_complex_name"),
					rs.getString("right_zone_id"), rs.getString("right_zone_name"),
					rs.getString("right_city_name")),
				rs.getString("selected_complex_id")));
	}

	@Override
	public Map<WorldcupPairKey, WorldcupPairVoteTally> findPairTallies(
		List<WorldcupPairKey> pairs) {
		if (pairs.isEmpty()) {
			return Map.of();
		}
		StringJoiner placeholders = new StringJoiner(", ");
		MapSqlParameterSource parameters = new MapSqlParameterSource();
		for (int index = 0; index < pairs.size(); index++) {
			placeholders.add("(:first" + index + ", :second" + index + ")");
			parameters.addValue("first" + index, pairs.get(index).firstComplexId());
			parameters.addValue("second" + index, pairs.get(index).secondComplexId());
		}
		Map<WorldcupPairKey, WorldcupPairVoteTally> result = new LinkedHashMap<>();
		jdbcTemplate.query(PAIR_TALLIES_SQL.formatted(placeholders), parameters, rs -> {
			WorldcupPairKey pair = new WorldcupPairKey(rs.getString("first_id"),
				rs.getString("second_id"));
			result.put(pair, new WorldcupPairVoteTally(pair, rs.getLong("first_votes"),
				rs.getLong("total_votes"), rs.getLong("distinct_visitors")));
		});
		return Map.copyOf(result);
	}
}
