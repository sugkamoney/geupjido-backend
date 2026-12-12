package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import com.geupjido.match.service.WorldcupThirtyRoundResult;
import com.geupjido.match.service.WorldcupThirtyRoundResultNotReadyException;
import com.geupjido.match.service.WorldcupThirtyRoundResultService;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorldcupThirtyRoundResultControllerTest {

	private static final String PATH = "/api/v1/worldcup/results/30";
	private final WorldcupThirtyRoundResultService service =
		mock(WorldcupThirtyRoundResultService.class);
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
		new WorldcupThirtyRoundResultController(service, new AnonymousVisitorCookie(false)))
		.setControllerAdvice(new WorldcupThirtyRoundResultExceptionHandler())
		.setMessageConverters(new MappingJackson2HttpMessageConverter(
			new ObjectMapper().registerModule(new JavaTimeModule())
				.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)))
		.build();

	@Test
	void 익명_쿠키가_없으면_새_쿠키를_발급하지_않고_404를_반환한다() throws Exception {
		var response = mockMvc.perform(get(PATH))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_FOUND"))
			.andReturn().getResponse();

		assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
		verifyNoInteractions(service);
	}

	@Test
	void 서른_판_미완료는_409로_구분한다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		when(service.getToday(anonymousId))
			.thenThrow(new WorldcupThirtyRoundResultNotReadyException());

		mockMvc.perform(get(PATH).cookie(cookie(anonymousId)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESULT_NOT_READY"));
	}

	@Test
	void 결과_응답에_초기_급지_비교_수치와_캐시_금지를_담는다() throws Exception {
		UUID anonymousId = UUID.randomUUID();
		WorldcupThirtyRoundResult result = new WorldcupThirtyRoundResult(
			10, 20, 10, 7, 3, 0, 0, 0,
			WorldcupThirtyRoundResult.State.READY,
			WorldcupThirtyRoundResult.Tendency.ALIGNED,
			new BigDecimal("70.0"), "이번에는 급지 순서와 같은 쪽을 주로 골랐어요");
		when(service.getToday(anonymousId)).thenReturn(
			new WorldcupThirtyRoundResultService.TodayResult(LocalDate.of(2026, 12, 12), result));

		var response = mockMvc.perform(get(PATH).cookie(cookie(anonymousId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value("2026-12-12"))
			.andExpect(jsonPath("$.resultRounds").value(30))
			.andExpect(jsonPath("$.alignedRounds").value(7))
			.andExpect(jsonPath("$.differentRounds").value(3))
			.andExpect(jsonPath("$.alignedPercent").value(70.0))
			.andExpect(jsonPath("$.state").value("READY"))
			.andReturn().getResponse();
		assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
	}

	private static Cookie cookie(UUID anonymousId) {
		return new Cookie(AnonymousVisitorCookie.NAME, anonymousId.toString());
	}
}
