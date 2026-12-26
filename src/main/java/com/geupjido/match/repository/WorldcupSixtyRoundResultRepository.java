package com.geupjido.match.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geupjido.match.service.WorldcupSixtyRoundResult;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Dated;

@Repository
public class WorldcupSixtyRoundResultRepository {

	private static final String FIND_LATEST_SQL = """
		SELECT result_date, result
		FROM worldcup_latest_sixty_round_result
		WHERE anonymous_id = :anonymousId
		""";

	private static final String SAVE_LATEST_SQL = """
		INSERT INTO worldcup_latest_sixty_round_result (anonymous_id, result_date, completed_at, result)
		VALUES (:anonymousId, :resultDate, :completedAt, CAST(:result AS jsonb))
		ON CONFLICT (anonymous_id) DO UPDATE
		SET result_date = EXCLUDED.result_date,
		    completed_at = EXCLUDED.completed_at,
		    result = EXCLUDED.result
		WHERE worldcup_latest_sixty_round_result.result_date < EXCLUDED.result_date
		""";

	private final NamedParameterJdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public WorldcupSixtyRoundResultRepository(
		NamedParameterJdbcTemplate jdbcTemplate, ObjectMapper objectMapper
	) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	public Optional<Dated> findLatest(UUID anonymousId) {
		return jdbcTemplate.query(FIND_LATEST_SQL,
			new MapSqlParameterSource("anonymousId", anonymousId),
			(rs, rowNum) -> new Dated(
				rs.getObject("result_date", LocalDate.class), readResult(rs.getString("result"))))
			.stream().findFirst();
	}

	public Optional<LocalDate> findLatestDate(UUID anonymousId) {
		return jdbcTemplate.query("""
			SELECT result_date
			FROM worldcup_latest_sixty_round_result
			WHERE anonymous_id = :anonymousId
			""", new MapSqlParameterSource("anonymousId", anonymousId),
			(rs, rowNum) -> rs.getObject("result_date", LocalDate.class)).stream().findFirst();
	}

	public void saveLatest(UUID anonymousId, Instant completedAt, Dated result) {
		try {
			jdbcTemplate.update(SAVE_LATEST_SQL, new MapSqlParameterSource()
				.addValue("anonymousId", anonymousId)
				.addValue("resultDate", result.date())
				.addValue("completedAt", OffsetDateTime.ofInstant(completedAt, ZoneOffset.UTC))
				.addValue("result", objectMapper.writeValueAsString(result.result())));
		} catch (JsonProcessingException exception) {
			throw new IllegalStateException("월드컵 60판 결과를 저장할 수 없습니다.", exception);
		}
	}

	private WorldcupSixtyRoundResult readResult(String json) {
		try {
			return objectMapper.readValue(json, WorldcupSixtyRoundResult.class);
		} catch (JsonProcessingException exception) {
			throw new DataRetrievalFailureException("저장한 월드컵 60판 결과를 읽을 수 없습니다.", exception);
		}
	}
}
