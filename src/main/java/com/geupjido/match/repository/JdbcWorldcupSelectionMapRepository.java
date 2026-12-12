package com.geupjido.match.repository;

import java.sql.Types;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.geupjido.match.model.WorldcupSelectionMapZoneCounts;

@Repository
public class JdbcWorldcupSelectionMapRepository implements WorldcupSelectionMapRepository {

	private static final String FIND_ALL_ZONE_COUNTS_SQL = """
		WITH selected_rounds AS (
		    SELECT vote.left_zone_id, vote.right_zone_id,
		           vote.left_complex_id, vote.right_complex_id,
		           vote.selected_complex_id
		    FROM worldcup_game AS game
		    JOIN worldcup_vote AS vote ON vote.game_id = game.id
		    WHERE game.anonymous_id = CAST(:anonymousId AS uuid)
		      AND game.mode = 'GENERAL'
		      AND game.matchups -> (vote.round_number - 1) ->> 'type' = 'CROSS_ZONE'
		      AND vote.left_zone_id <> vote.right_zone_id
		), zone_counts AS (
		    SELECT side.zone_id,
		           COUNT(*) AS comparison_count,
		           COUNT(*) FILTER (WHERE side.chosen) AS selection_count
		    FROM selected_rounds AS vote
		    CROSS JOIN LATERAL (VALUES
		        (vote.left_zone_id, vote.selected_complex_id = vote.left_complex_id),
		        (vote.right_zone_id, vote.selected_complex_id = vote.right_complex_id)
		    ) AS side(zone_id, chosen)
		    GROUP BY side.zone_id
		)
		SELECT zone.id AS zone_id,
		       COALESCE(counts.comparison_count, 0) AS comparison_count,
		       COALESCE(counts.selection_count, 0) AS selection_count
		FROM zone
		JOIN city ON city.id = zone.city_id
		JOIN region ON region.code = city.region_code AND region.is_active = TRUE
		LEFT JOIN zone_counts AS counts ON counts.zone_id = zone.id
		ORDER BY region.display_order, city.name, zone.name, zone.id
		""";

	private final NamedParameterJdbcTemplate jdbcTemplate;

	public JdbcWorldcupSelectionMapRepository(NamedParameterJdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public List<WorldcupSelectionMapZoneCounts> findAllZoneCounts(UUID anonymousId) {
		return jdbcTemplate.query(FIND_ALL_ZONE_COUNTS_SQL,
			new MapSqlParameterSource().addValue("anonymousId", anonymousId, Types.OTHER),
			(rs, rowNum) -> new WorldcupSelectionMapZoneCounts(
				rs.getString("zone_id"), rs.getLong("comparison_count"),
				rs.getLong("selection_count")));
	}
}
