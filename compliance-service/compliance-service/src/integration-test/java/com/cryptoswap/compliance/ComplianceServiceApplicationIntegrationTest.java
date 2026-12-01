package com.cryptoswap.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.GroupListing;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
class ComplianceServiceApplicationIntegrationTest extends FullContextIntegrationTest {

  private final JdbcTemplate jdbcTemplate;
  private final String kafkaBrokers;
  private final Flyway flyway;

  @Autowired
  ComplianceServiceApplicationIntegrationTest(ObjectMapper objectMapper, JdbcTemplate jdbcTemplate,
    Environment environment, Flyway flyway) {
    super(objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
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
    try (var admin = AdminClient
      .create(Map.<String, Object>of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaBrokers))) {

      // when
      var nodes = admin.describeCluster().nodes().get(10, TimeUnit.SECONDS);

      // then
      assertThat(nodes).hasSize(1);
    }
  }

  // The request consumer keeps the group it had under Spring Kafka, so offsets committed before the move still apply.
  @Test
  void shouldConsumeInTheServicesOwnGroups() throws Exception {
    // given
    try (var admin = AdminClient
      .create(Map.<String, Object>of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaBrokers))) {

      // when
      await().atMost(20, TimeUnit.SECONDS).until(() -> groupIds(admin).size() >= 2);

      // then
      assertThat(groupIds(admin)).contains("compliance-service", "compliance-service-dead-letters");
    }
  }

  private static List<String> groupIds(AdminClient admin) throws Exception {
    return admin.listGroups().all().get(10, TimeUnit.SECONDS).stream().map(GroupListing::groupId).toList();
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
