package com.cryptoswap.exchange.infrastructure.stream;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// outbox.records, tagged status=NEW or FAILED: the outbox records waiting to be sent and those whose
// retries are spent, refreshed every application.outbox-metrics.refresh (a minute). The alerts on a FAILED record and on NEW
// records left unsent read it. A read that fails keeps the last values.
@Slf4j
@Component
class OutboxMetrics {

  static final String GAUGE = "outbox.records";
  private static final String COUNT = "select count(*) from exchange_outbox_record where status = ?";

  private final JdbcTemplate jdbcTemplate;
  private final Map<String, AtomicLong> counts = Map.of("NEW", new AtomicLong(), "FAILED", new AtomicLong());

  OutboxMetrics(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
    this.jdbcTemplate = jdbcTemplate;
    counts.forEach((status, count) -> Gauge.builder(GAUGE, count, AtomicLong::get).tag("status", status)
      .register(meterRegistry));
  }

  @Scheduled(fixedDelayString = "${application.outbox-metrics.refresh}")
  void refresh() {
    try {
      counts.forEach((status, count) -> {
        var value = jdbcTemplate.queryForObject(COUNT, Long.class, status);
        count.set(value == null ? 0 : value);
      });
    } catch (DataAccessException e) {
      log.warn("Outbox record counts not refreshed reason={}", e.getMessage());
    }
  }
}
