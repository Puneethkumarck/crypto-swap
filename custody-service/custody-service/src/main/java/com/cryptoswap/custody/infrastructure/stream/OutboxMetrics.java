package com.cryptoswap.custody.infrastructure.stream;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class OutboxMetrics {

  static final String RECORDS = "outbox.records";
  static final List<String> STATUSES = List.of("NEW", "FAILED");
  private static final String COUNT = "SELECT COUNT(*) FROM custody_outbox_record WHERE status = ?";

  OutboxMetrics(MeterRegistry meterRegistry, JdbcTemplate jdbcTemplate) {
    for (var status : STATUSES) {
      Gauge.builder(RECORDS, () -> count(jdbcTemplate, status))
        .tag("status", status)
        .description("Outbox records of custody-service by status")
        .register(meterRegistry);
    }
  }

  private static long count(JdbcTemplate jdbcTemplate, String status) {
    return Objects.requireNonNullElse(jdbcTemplate.queryForObject(COUNT, Long.class, status), 0L);
  }
}
