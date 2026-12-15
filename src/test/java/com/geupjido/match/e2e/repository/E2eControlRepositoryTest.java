package com.geupjido.match.e2e.repository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class E2eControlRepositoryTest {

	@Test
	void refusesToMutateAnotherDatabase() {
		JdbcTemplate jdbc = mock(JdbcTemplate.class);
		when(jdbc.queryForObject("SELECT current_database()", String.class))
			.thenReturn("geupjido_dev");

		E2eControlRepository repository = new E2eControlRepository(jdbc, null);

		assertThatThrownBy(repository::reset)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("geupjido_e2e");
	}
}
