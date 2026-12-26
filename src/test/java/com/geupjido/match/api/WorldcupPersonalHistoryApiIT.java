package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geupjido.match.model.GeneratedMatchGame;
import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.Matchup;
import com.geupjido.match.model.WorldcupGameMode;
import com.geupjido.match.repository.MatchCandidateRepository;
import com.geupjido.match.repository.WorldcupGameRepository;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGIS_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class WorldcupPersonalHistoryApiIT {

	private static final String PATH = "/api/v1/worldcup/selections/history";
	private static final Instant FIRST_DAY = Instant.parse("2026-11-01T03:00:00Z");

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private MatchCandidateRepository candidateRepository;
	@Autowired private WorldcupGameRepository gameRepository;
	@Autowired private JdbcTemplate jdbcTemplate;

	@Test
	void 쿠키가_없으면_빈_기록이고_잘못된_요청은_거절하며_OpenAPI에_노출된다()
		throws Exception {
		var response = mockMvc.perform(get(PATH)).andExpect(status().isOk())
			.andReturn().getResponse();
		JsonNode body = objectMapper.readTree(response.getContentAsString());
		assertThat(body.path("page").asInt()).isEqualTo(1);
		assertThat(body.path("pageSize").asInt()).isEqualTo(4);
		assertThat(body.path("totalCount").asInt()).isZero();
		assertThat(body.path("totalPages").asInt()).isZero();
		assertThat(body.path("items")).isEmpty();
		assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
		assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");

		mockMvc.perform(get(PATH).param("page", "0"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH).param("zoneId", " "))
			.andExpect(status().isBadRequest());
		JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		JsonNode historyFields = openApiEntryFields(docs, PATH);
		assertThat(historyFields.has("consensus")).isTrue();
		for (String side : List.of("left", "right")) {
			JsonNode card = resolveSchema(docs, historyFields.path(side));
			assertThat(card.at("/properties/cityName/type").asText()).isEqualTo("string");
		}
		JsonNode timelineFields = openApiEntryFields(docs, "/api/v1/worldcup/timeline");
		assertThat(timelineFields.has("displayName")).isTrue();
		assertThat(timelineFields.has("mine")).isTrue();
	}

	@Test
	void 일반_월드컵의_실제_선택만_최신순으로_보이며_권역_필터는_권역간_대결만_남긴다()
		throws Exception {
		List<String> zones = zoneIds();
		String suffix = suffix();
		Matchup cross = matchup(MatchType.CROSS_ZONE,
			card("l-" + suffix, "저장된 왼쪽 단지", zones.get(0), "저장된 왼쪽 권역"),
			card("r-" + suffix, "저장된 오른쪽 단지", zones.get(1), "저장된 오른쪽 권역"));
		Matchup within = matchup(MatchType.WITHIN_ZONE,
			card("w-" + suffix, "권역 안 왼쪽", zones.get(0), "권역 안"),
			card("x-" + suffix, "권역 안 오른쪽", zones.get(0), "권역 안"));
		UUID mine = UUID.randomUUID();
		long generalGame = gameRepository.save(mine,
			game(zones.get(0), List.of(cross, within)), FIRST_DAY).id();
		insertVote(generalGame, 1, cross, cross.left().complexId(), FIRST_DAY.plusSeconds(1));
		insertVote(generalGame, 2, within, within.right().complexId(), FIRST_DAY.plusSeconds(2));
		gameRepository.saveSkip(generalGame, 3);
		long zoneGame = gameRepository.save(mine, zoneGame(zones.get(0), within),
			FIRST_DAY.plusSeconds(3), WorldcupGameMode.ZONE_COMPLEX).id();
		insertVote(zoneGame, 1, within, within.left().complexId(), FIRST_DAY.plusSeconds(3));
		long anotherGame = gameRepository.save(UUID.randomUUID(), game(zones.get(0), List.of(cross)),
			FIRST_DAY.plusSeconds(4)).id();
		insertVote(anotherGame, 1, cross, cross.right().complexId(), FIRST_DAY.plusSeconds(4));

		JsonNode all = response(mine, null, 1);
		assertThat(all.path("totalCount").asInt()).isEqualTo(2);
		assertThat(all.path("items")).hasSize(2);
		assertThat(all.path("items").get(0).path("matchType").asText())
			.isEqualTo("WITHIN_ZONE");
		assertThat(all.path("items").get(1).path("selectedAt").asText())
			.isEqualTo(FIRST_DAY.plusSeconds(1).toString());
		assertThat(all.path("items").get(1).path("left").path("name").asText())
			.isEqualTo("저장된 왼쪽 단지");
		assertThat(all.path("items").get(1).path("left").path("zoneName").asText())
			.isEqualTo("저장된 왼쪽 권역");
		assertThat(all.path("items").get(1).path("consensus").path("state").asText())
			.isEqualTo("COLLECTING");
		assertThat(all.path("items").get(1).path("consensus").path("selectedPercent").isNull())
			.isTrue();
		assertThat(all.path("items").get(1).path("consensus").path("validVoteCount").isNull())
			.isTrue();

		for (String zone : zones) {
			JsonNode filtered = response(mine, zone, 1);
			assertThat(filtered.path("totalCount").asInt()).isEqualTo(1);
			assertThat(filtered.path("items").get(0).path("matchType").asText())
				.isEqualTo("CROSS_ZONE");
		}
	}

	@Test
	void 시구_이름은_저장된_카드를_우선하고_예전_카드는_투표_권역에서_채운다() throws Exception {
		List<String> zones = zoneIds();
		String suffix = suffix();
		Matchup pair = matchup(MatchType.CROSS_ZONE,
			card("l-" + suffix, "왼쪽", zones.get(0), "왼쪽 권역", "저장된 왼쪽 구"),
			card("r-" + suffix, "오른쪽", zones.get(1), "오른쪽 권역", "저장된 오른쪽 구"));
		UUID mine = UUID.randomUUID();
		long gameId = gameRepository.save(mine, game(zones.get(0), List.of(pair)), FIRST_DAY).id();
		jdbcTemplate.update("""
			UPDATE worldcup_game
			SET matchups = matchups #- '{1,left,cityName}' #- '{1,right,cityName}'
			WHERE id = ?
			""", gameId);
		insertVote(gameId, 1, pair, pair.left().complexId(), FIRST_DAY.plusSeconds(1));
		insertVote(gameId, 2, pair, pair.right().complexId(), FIRST_DAY.plusSeconds(2));

		JsonNode items = response(mine, zones.get(0), 1).path("items");
		assertThat(items).hasSize(2);
		assertThat(items.get(0).path("left").path("cityName").asText()).isEqualTo(cityName(zones.get(0)));
		assertThat(items.get(0).path("right").path("cityName").asText()).isEqualTo(cityName(zones.get(1)));
		assertThat(items.get(1).path("left").path("cityName").asText()).isEqualTo("저장된 왼쪽 구");
		assertThat(items.get(1).path("right").path("cityName").asText()).isEqualTo("저장된 오른쪽 구");
	}

	@Test
	void 공개_비율은_서로_다른_열_방문자부터_보이고_같은_날_중복은_제외한다()
		throws Exception {
		List<String> zones = zoneIds();
		String suffix = suffix();
		Matchup pair = matchup(MatchType.CROSS_ZONE,
			card("l-" + suffix, "왼쪽", zones.get(0), "왼쪽 권역"),
			card("r-" + suffix, "오른쪽", zones.get(1), "오른쪽 권역"));
		UUID mine = UUID.randomUUID();
		for (int index = 0; index < 9; index++) {
			UUID visitor = index == 0 ? mine : UUID.randomUUID();
			long gameId = gameRepository.save(visitor, game(zones.get(0), List.of(pair)),
				FIRST_DAY.plusSeconds(index)).id();
			insertVote(gameId, 1, pair, pair.left().complexId(), FIRST_DAY.plusSeconds(index));
		}
		JsonNode collecting = response(mine, null, 1).path("items").get(0).path("consensus");
		assertThat(collecting.path("state").asText()).isEqualTo("COLLECTING");
		assertThat(collecting.path("validVoteCount").isNull()).isTrue();

		long tenthGame = gameRepository.save(UUID.randomUUID(), game(zones.get(0), List.of(pair)),
			FIRST_DAY.plusSeconds(9)).id();
		insertVote(tenthGame, 1, pair, pair.right().complexId(), FIRST_DAY.plusSeconds(9));
		JsonNode visible = response(mine, null, 1).path("items").get(0).path("consensus");
		assertThat(visible.path("state").asText()).isEqualTo("VISIBLE");
		assertThat(visible.path("selectedPercent").asInt()).isEqualTo(90);
		assertThat(visible.path("validVoteCount").asLong()).isEqualTo(10);

		Matchup reversed = matchup(MatchType.CROSS_ZONE, pair.right(), pair.left());
		long duplicateGame = gameRepository.save(mine, game(zones.get(0), List.of(reversed)),
			FIRST_DAY.plusSeconds(20)).id();
		insertVote(duplicateGame, 1, reversed, pair.right().complexId(),
			FIRST_DAY.plusSeconds(20));
		assertThat(response(mine, null, 1).path("items").get(1)
			.path("consensus").path("selectedPercent").asInt()).isEqualTo(90);

		long nextDayGame = gameRepository.save(mine, game(zones.get(0), List.of(reversed)),
			FIRST_DAY.plusSeconds(86400)).id();
		insertVote(nextDayGame, 1, reversed, pair.right().complexId(),
			FIRST_DAY.plusSeconds(86400));
		JsonNode items = response(mine, null, 1).path("items");
		assertThat(items).hasSize(3);
		assertThat(items.get(0).path("consensus").path("selectedPercent").asInt())
			.isEqualTo(18);
		assertThat(items.get(2).path("consensus").path("selectedPercent").asInt())
			.isEqualTo(82);
		assertThat(items.get(2).path("consensus").path("validVoteCount").asLong())
			.isEqualTo(11);
	}

	@Test
	void 권역_필터를_먼저_적용하고_각_범위에서_최근_백_건을_네_건씩_나눈다()
		throws Exception {
		List<String> zones = zoneIds();
		String suffix = suffix();
		Matchup cross = matchup(MatchType.CROSS_ZONE,
			card("c-" + suffix, "오래된 선택", zones.get(0), "왼쪽 권역"),
			card("d-" + suffix, "상대", zones.get(1), "오른쪽 권역"));
		Matchup within = matchup(MatchType.WITHIN_ZONE,
			card("e-" + suffix, "최근 선택", zones.get(0), "왼쪽 권역"),
			card("f-" + suffix, "상대", zones.get(0), "왼쪽 권역"));
		UUID mine = UUID.randomUUID();
		List<Long> gameIds = new ArrayList<>();
		long oldGame = gameRepository.save(mine, game(zones.get(0), List.of(cross)),
			FIRST_DAY).id();
		insertVote(oldGame, 1, cross, cross.left().complexId(), FIRST_DAY);
		for (int index = 0; index < 101; index++) {
			int round = index % 10 + 1;
			if (round == 1) {
				long gameId = gameRepository.save(mine, game(zones.get(0), List.of(within)),
					FIRST_DAY.plusSeconds(index + 1L)).id();
				gameIds.add(gameId);
			}
			insertVote(gameIds.getLast(), round, within, within.left().complexId(),
				FIRST_DAY.plusSeconds(index + 1L));
		}

		JsonNode first = response(mine, null, 1);
		assertThat(first.path("totalCount").asInt()).isEqualTo(100);
		assertThat(first.path("totalPages").asInt()).isEqualTo(25);
		assertThat(first.path("items")).hasSize(4);
		assertThat(first.path("items").get(3).path("selectedAt").asText())
			.isEqualTo(FIRST_DAY.plusSeconds(98).toString());
		assertThat(response(mine, null, 2).path("items").get(0).path("selectedAt").asText())
			.isEqualTo(FIRST_DAY.plusSeconds(97).toString());
		JsonNode last = response(mine, null, 25).path("items");
		assertThat(last).hasSize(4);
		assertThat(last.get(3).path("selectedAt").asText()).isEqualTo(FIRST_DAY.plusSeconds(2).toString());
		assertThat(response(mine, null, 26).path("items")).isEmpty();
		JsonNode filtered = response(mine, zones.get(0), 1);
		assertThat(filtered.path("pageSize").asInt()).isEqualTo(4);
		assertThat(filtered.path("totalCount").asInt()).isEqualTo(1);
		assertThat(filtered.path("items").get(0).path("left").path("name").asText())
			.isEqualTo("오래된 선택");
	}

	private static JsonNode openApiEntryFields(JsonNode docs, String path) {
		JsonNode response = docs.path("paths").path(path)
			.at("/get/responses/200/content/application~1json/schema");
		JsonNode entry = resolveSchema(docs, response).at("/properties/items/items");
		return resolveSchema(docs, entry).path("properties");
	}

	private static JsonNode resolveSchema(JsonNode docs, JsonNode schema) {
		String reference = schema.path("$ref").asText();
		assertThat(reference).startsWith("#/components/schemas/");
		return docs.at(reference.substring(1));
	}

	private List<String> zoneIds() {
		return candidateRepository.findActiveZones().stream().map(zone -> zone.zoneId())
			.distinct().limit(2).toList();
	}

	private static String suffix() {
		return UUID.randomUUID().toString().substring(0, 8);
	}

	private static MatchCard card(String id, String name, String zoneId, String zoneName) {
		return card(id, name, zoneId, zoneName, "서울");
	}

	private static MatchCard card(String id, String name, String zoneId, String zoneName, String cityName) {
		return new MatchCard(id, name, cityName, zoneName, new BigDecimal("2.0"),
			100, 2000, null, zoneId, "seoul", new BigDecimal("2.0"));
	}

	private String cityName(String zoneId) {
		return jdbcTemplate.queryForObject("""
			SELECT city.name
			FROM zone
			JOIN city ON city.id = zone.city_id
			WHERE zone.id = ?
			""", String.class, zoneId);
	}

	private static Matchup matchup(MatchType type, MatchCard left, MatchCard right) {
		return new Matchup(type, left, right);
	}

	private static GeneratedMatchGame game(String zoneId, List<Matchup> matchups) {
		List<Matchup> ten = new ArrayList<>(matchups);
		while (ten.size() < 10) {
			ten.add(matchups.getFirst());
		}
		return new GeneratedMatchGame(zoneId, new BigDecimal("0.2"), ten);
	}

	private static GeneratedMatchGame zoneGame(String zoneId, Matchup matchup) {
		return new GeneratedMatchGame(zoneId, null, Collections.nCopies(10, matchup));
	}

	private void insertVote(long gameId, int round, Matchup matchup, String selected,
		Instant selectedAt) {
		jdbcTemplate.update("""
			INSERT INTO worldcup_vote
			    (game_id, round_number, left_complex_id, right_complex_id, selected_complex_id,
		     selected_at, left_zone_id, right_zone_id)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?)
			""", gameId, round, matchup.left().complexId(), matchup.right().complexId(),
			selected, OffsetDateTime.ofInstant(selectedAt, ZoneOffset.UTC),
			matchup.left().zoneId(), matchup.right().zoneId());
	}

	private JsonNode response(UUID visitor, String zoneId, int page) throws Exception {
		var request = get(PATH).param("page", String.valueOf(page))
			.cookie(new Cookie(AnonymousVisitorCookie.NAME, visitor.toString()));
		if (zoneId != null) {
			request.param("zoneId", zoneId);
		}
		return objectMapper.readTree(mockMvc.perform(request).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString());
	}
}
