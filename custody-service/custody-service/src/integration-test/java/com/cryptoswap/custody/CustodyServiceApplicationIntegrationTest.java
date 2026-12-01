package com.cryptoswap.custody;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
class CustodyServiceApplicationIntegrationTest extends FullContextIntegrationTest {

  private final JdbcTemplate jdbcTemplate;
  private final Flyway flyway;

  @Autowired
  CustodyServiceApplicationIntegrationTest(ObjectMapper objectMapper, JdbcTemplate jdbcTemplate, Flyway flyway) {
    super(objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.flyway = flyway;
  }

  @Test
  void shouldReachTheMysqlContainer() {
    // when
    var version = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);

    // then
    assertThat(version).startsWith("8.4.");
  }

  @Test
  void shouldHaveRunFlyway() {
    // when
    var historyTables = jdbcTemplate.queryForObject("""
      SELECT COUNT(*) FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_name = 'flyway_schema_history'
      """, Integer.class);

    // then
    assertThat(historyTables).isEqualTo(1);
    assertThat(flyway.info().pending()).isEmpty();
  }
}
