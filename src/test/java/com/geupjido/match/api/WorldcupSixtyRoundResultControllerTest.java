package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.geupjido.match.service.WorldcupSixtyRoundResult;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Metric;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricState;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.PersonalityType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Strength;
import com.geupjido.match.service.WorldcupSixtyRoundResult.TypeScore;
import com.geupjido.match.service.WorldcupSixtyRoundResultNotReadyException;
import com.geupjido.match.service.WorldcupSixtyRoundResultService;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorldcupSixtyRoundResultControllerTest {

	private static final String PATH = "/api/v1/worldcup/results/60";
	private final WorldcupSixtyRoundResultService service =
		mock(WorldcupSixtyRoundResultService.class);
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
		new WorldcupSixtyRoundResultController(service, new AnonymousVisitorCookie(false)))
		.setControllerAdvice(new WorldcupSixtyRoundResultExceptionHandler())
		.setMessageConverters(new MappingJackson2HttpMessageConverter(
			new ObjectMapper().registerModule(new JavaTimeModule())
				.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)))
		.build();

	@Test
	void 쿠키가_없으면_발급하지_않고_404를_반환한다() throws Exception {
		var response = mockMvc.perform(get(PATH))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_FOUND"))
			.andReturn().getResponse();
		assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
		verifyNoInteractions(service);
	}

	@Test
	void 예순_판_미완료는_409를_반환한다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		when(service.getToday(anonymousId))
			.thenThrow(new WorldcupSixtyRoundResultNotReadyException());
		mockMvc.perform(get(PATH).cookie(cookie(anonymousId)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));
	}

	@Test
	void 결과에_유형과_지표의_근거_및_캐시_금지를_담는다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		WorldcupSixtyRoundResult result = new WorldcupSixtyRoundResult(
			1, 59, PersonalityType.NEW_BUILD, Strength.EARLY,
			"오늘의 선택은 신축 개척파에 가까워요", true,
			List.of(new TypeScore(PersonalityType.NEW_BUILD, 1, 1,
				new BigDecimal("0.1667"), new BigDecimal("100.0"))),
			List.of(new Metric(MetricType.NEW_BUILD, 1, 1, 5,
				MetricState.INSUFFICIENT, null)));
		when(service.getToday(anonymousId)).thenReturn(
			new WorldcupSixtyRoundResultService.TodayResult(LocalDate.of(2026, 12, 12), result));

		var response = mockMvc.perform(get(PATH).cookie(cookie(anonymousId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value("2026-12-12"))
			.andExpect(jsonPath("$.resultRounds").value(60))
			.andExpect(jsonPath("$.representativeType").value("NEW_BUILD"))
			.andExpect(jsonPath("$.representativeLabel").value("신축 개척파"))
			.andExpect(jsonPath("$.strength").value("EARLY"))
			.andExpect(jsonPath("$.shareImageAvailable").value(true))
			.andExpect(jsonPath("$.types[0].eligibleRounds").value(1))
			.andExpect(jsonPath("$.types[0].supportingRounds").value(1))
			.andExpect(jsonPath("$.metrics[0].state").value("INSUFFICIENT"))
			.andExpect(jsonPath("$.metrics[0].percent").value(org.hamcrest.Matchers.nullValue()))
			.andReturn().getResponse();
		assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
	}

	@Test
	void 근거_없는_결과는_유형과_공유_이미지_표시를_비운다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		WorldcupSixtyRoundResult result = new WorldcupSixtyRoundResult(
			0, 60, null, null, "오늘은 유형을 계산할 만한 선택이 없어요",
			false, List.of(), List.of());
		when(service.getToday(anonymousId)).thenReturn(
			new WorldcupSixtyRoundResultService.TodayResult(LocalDate.of(2026, 12, 12), result));
		mockMvc.perform(get(PATH).cookie(cookie(anonymousId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.representativeType").value(org.hamcrest.Matchers.nullValue()))
			.andExpect(jsonPath("$.shareImageAvailable").value(false));
	}

	private static Cookie cookie(UUID anonymousId) {
		return new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
	}
}
