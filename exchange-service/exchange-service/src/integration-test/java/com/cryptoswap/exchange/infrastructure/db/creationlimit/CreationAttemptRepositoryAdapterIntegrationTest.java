package com.cryptoswap.exchange.infrastructure.db.creationlimit;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.creationlimit.CreationAttemptRepository;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class CreationAttemptRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final CreationAttemptRepository attempts;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  CreationAttemptRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, CreationAttemptRepository attempts,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.attempts = attempts;
    this.jdbcTemplate = jdbcTemplate;
  }

  @Test
  void shouldCountTheKeysAttemptsAfterAnInstantOnly() {
    // given
    var key = uniqueIpKey();
    var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    attempts.record(key, now.minus(Duration.ofHours(2)));
    attempts.record(key, now.minus(Duration.ofMinutes(10)));
    attempts.record(key, now);
    attempts.record(uniqueIpKey(), now);

    // when
    var actual = attempts.countAfter(key, now.minus(Duration.ofHours(1)));

    // then
    assertThat(actual).isEqualTo(2);
  }

  @Test
  void shouldStoreTheKeyAndTheTimeOnly() {
    // given
    var key = uniqueIpKey();
    var now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    // when
    attempts.record(key, now);

    // then
    var columns = jdbcTemplate.queryForList("select column_name from information_schema.columns "
      + "where table_schema = database() and table_name = 'exchange_creation_attempt'", String.class);
    assertThat(columns).containsExactlyInAnyOrder("id", "ip_key", "attempted_at");
    assertThat(jdbcTemplate.queryForObject("select count(*) from exchange_creation_attempt where ip_key = ?",
      Integer.class, key.value())).isEqualTo(1);
  }

  @Test
  void shouldDeleteTheAttemptsBeforeAnInstantOfEveryKey() {
    // given
    var key = uniqueIpKey();
    var other = uniqueIpKey();
    var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    var cutOff = now.minus(Duration.ofHours(1));
    attempts.record(key, now.minus(Duration.ofHours(2)));
    attempts.record(other, now.minus(Duration.ofHours(3)));
    attempts.record(key, now.minus(Duration.ofMinutes(10)));

    // when
    var deleted = attempts.deleteBefore(cutOff);

    // then
    assertThat(deleted).isGreaterThanOrEqualTo(2);
    assertThat(attempts.countAfter(key, Instant.EPOCH)).isEqualTo(1);
    assertThat(attempts.countAfter(other, Instant.EPOCH)).isZero();
  }
}
