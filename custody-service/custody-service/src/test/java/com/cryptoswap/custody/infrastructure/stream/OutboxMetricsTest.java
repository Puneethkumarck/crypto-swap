package com.cryptoswap.custody.infrastructure.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxMetricsTest {

  private static final String COUNT = "SELECT COUNT(*) FROM custody_outbox_record WHERE status = ?";

  @Mock
  private JdbcTemplate jdbcTemplate;

  @Test
  void shouldGaugeTheRecordsWaitingAndTheRecordsThatFailed() {
    // given
    var registry = new SimpleMeterRegistry();
    given(jdbcTemplate.queryForObject(COUNT, Long.class, "NEW")).willReturn(3L);
    given(jdbcTemplate.queryForObject(COUNT, Long.class, "FAILED")).willReturn(1L);
    new OutboxMetrics(registry, jdbcTemplate);

    // when
    var actual = Map.of(
      "NEW", registry.get(OutboxMetrics.RECORDS).tag("status", "NEW").gauge().value(),
      "FAILED", registry.get(OutboxMetrics.RECORDS).tag("status", "FAILED").gauge().value());

    // then
    assertThat(actual).isEqualTo(Map.of("NEW", 3.0, "FAILED", 1.0));
  }
}
