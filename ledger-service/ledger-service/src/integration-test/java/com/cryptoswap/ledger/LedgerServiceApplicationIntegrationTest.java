package com.cryptoswap.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.ledger.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaAdmin;

@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
class LedgerServiceApplicationIntegrationTest extends FullContextIntegrationTest {

  private final JdbcTemplate jdbcTemplate;
  private final KafkaAdmin kafkaAdmin;
  private final Flyway flyway;

  @Autowired
  LedgerServiceApplicationIntegrationTest(ObjectMapper objectMapper, JdbcTemplate jdbcTemplate,
    KafkaAdmin kafkaAdmin, Flyway flyway) {
    super(objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.kafkaAdmin = kafkaAdmin;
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
  void shouldReachTheKafkaContainer() throws Exception {
    // given
    try (var admin = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {

      // when
      var nodes = admin.describeCluster().nodes().get(10, TimeUnit.SECONDS);

      // then
      assertThat(nodes).hasSize(1);
    }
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

  @Test
  void shouldHaveCreatedTheLedgerAndOutboxTables() {
    // when
    var tables = jdbcTemplate.queryForList(
      """
        SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
        """,
      String.class);

    // then
    assertThat(tables).containsExactlyInAnyOrder("posting", "posting_entry", "posting_refusal", "posting_reference",
      "account_balance_view", "ledger_service_outbox_record", "ledger_service_outbox_instance",
      "ledger_service_outbox_partition");
  }
}
