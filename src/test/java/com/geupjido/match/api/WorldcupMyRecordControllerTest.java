package com.geupjido.match.api;

import java.time.LocalDate;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.geupjido.match.service.WorldcupDailyProgress;
import com.geupjido.match.service.WorldcupMyRecord;
import com.geupjido.match.service.WorldcupMyRecordService;
import com.geupjido.user.api.AnonymousVisitorCookie;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorldcupMyRecordControllerTest {

	private static final String PATH = "/api/v1/worldcup/me";
	private final WorldcupMyRecordService service = mock(WorldcupMyRecordService.class);
	private final MockMvc mockMvc = MockMvcBuilders
		.standaloneSetup(new WorldcupMyRecordController(service, new AnonymousVisitorCookie(false)))
		.build();

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"invalid", "00000000-0000-0000-0000-000000000000"})
	void 유효한_쿠키가_없으면_발급_없이_초기_상태를_반환한다(String cookieValue) throws Exception {
		var today = new WorldcupDailyProgress(LocalDate.of(2026, 12, 26), 60, 0, 60, 30, 30);
		when(service.get(null)).thenReturn(new WorldcupMyRecord(null, null, 0, today, null, null));

		var request = get(PATH);
		if (cookieValue != null) {
			request.cookie(new Cookie(AnonymousVisitorCookie.NAME, cookieValue));
		}
		mockMvc.perform(request)
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
			.andExpect(jsonPath("$.displayName").value(nullValue()))
			.andExpect(jsonPath("$.displayNumber").value(nullValue()))
			.andExpect(jsonPath("$.totalCompletedRounds").value(0))
			.andExpect(jsonPath("$.todayCompletedRounds").value(0))
			.andExpect(jsonPath("$.todayRemainingRounds").value(60))
			.andExpect(jsonPath("$.nextScheduledAt").value(nullValue()))
			.andExpect(jsonPath("$.latestSixtyRoundResultDate").value(nullValue()));
	}
}
