package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch.Status;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import io.namastack.outbox.Outbox;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// The watch's change and its outbox record commit together, keyed by the Exchange ID.
class DepositWatchCommandHandlerIntegrationTest extends FullContextIntegrationTest {

  @MockitoSpyBean
  private Outbox outbox;

  private final DepositWatchCommandHandler handler;
  private final DepositWatchRepository repository;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  DepositWatchCommandHandlerIntegrationTest(ObjectMapper objectMapper, DepositWatchCommandHandler handler,
    DepositWatchRepository repository, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.handler = handler;
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @Test
  void shouldWriteTheCreditToTheOutboxKeyedByTheExchangeId() {
    // given
    var request = aWatchDeposit().exchangeId(UUID.randomUUID()).idempotencyReference(UUID.randomUUID().toString())
      .build();
    handler.handle(request);
    var watch = repository.findByReference(request.idempotencyReference()).orElseThrow();

    // when
    handler.credit(watch.id(), new BigDecimal("12.5"));

    // then
    assertThat(repository.findById(watch.id()).map(DepositWatch::getCurrentState)).contains(Status.CREDITED);
    assertThat(outboxRecordsKeyed(request.exchangeId().toString())).isEqualTo(1);
  }

  @Test
  void shouldLeaveTheWatchOpenWhenTheOutboxWriteFails() {
    // given
    var request = aWatchDeposit().exchangeId(UUID.randomUUID()).idempotencyReference(UUID.randomUUID().toString())
      .build();
    handler.handle(request);
    var watch = repository.findByReference(request.idempotencyReference()).orElseThrow();
    willThrow(new IllegalStateException("outbox down")).given(outbox)
      .schedule(argThat(payload -> payload instanceof DepositCreditedEvent), eq(request.exchangeId().toString()));

    // when / then
    assertThatThrownBy(() -> handler.credit(watch.id(), new BigDecimal("12.5")))
      .isInstanceOf(IllegalStateException.class);
    assertThat(repository.findById(watch.id()).map(DepositWatch::getCurrentState)).contains(Status.WATCHING);
    assertThat(outboxRecordsKeyed(request.exchangeId().toString())).isZero();
  }

  private int outboxRecordsKeyed(String key) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from venue_outbox_record where record_key = ?", Integer.class, key));
  }
}
