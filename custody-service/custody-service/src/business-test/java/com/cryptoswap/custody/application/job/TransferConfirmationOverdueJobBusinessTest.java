package com.cryptoswap.custody.application.job;

import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.ethSweepCall;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.sweepCommand;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sent;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

// The overdue job runs every 200 ms against a one-second confirmation deadline: a send BitGo
// accepted whose webhook never reports it confirmed is alerted on once, and stays in flight (#85).
@TestPropertySource(properties = {
  "application.schedule.transfer-confirmation-overdue.enabled=true",
  "application.schedule.transfer-confirmation-overdue.initial-delay=PT0.2S",
  "application.schedule.transfer-confirmation-overdue.fixed-delay=PT0.2S",
  "application.transfer.confirmation-deadline=PT1S"})
@ExtendWith(OutputCaptureExtension.class)
class TransferConfirmationOverdueJobBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final String ALERT = "Transfer accepted by the vendor has not confirmed on chain in time; it stays "
    + "in flight, an operator must check it transferId=";

  private final JdbcTemplate jdbcTemplate;
  private final KafkaTopicWriter requests;
  private final String bootstrapServers;

  @Autowired
  TransferConfirmationOverdueJobBusinessTest(@LocalServerPort int port, ApplicationContext context,
    ObjectMapper objectMapper, JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.requests = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @Test
  void shouldAlertOnceOnAnAcceptedSendThatHasNotConfirmedInTimeAndLeaveItInFlight(CapturedOutput output) {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubVerifyAddress(ETH_COIN, VENUE_ADDRESS, true);
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, command.exchangeId().toString(), command);

    // then
    await().atMost(WAIT).until(() -> alertedOn(command.idempotencyReference()));
    var transferId = jdbcTemplate.queryForObject("SELECT public_id FROM transfer WHERE idempotency_reference = ?",
      String.class, command.idempotencyReference());
    try (var results = new KafkaTopicReader(bootstrapServers, CustodyTopics.TRANSFER_RESULTS)) {
      // Several more runs of the job pass meanwhile.
      assertThat(results.readFor(Duration.ofSeconds(2))).isEmpty();
    }
    assertThat(output.getOut().split(ALERT + transferId, -1)).hasSize(2);
    assertThat(jdbcTemplate.queryForObject("SELECT status FROM transfer WHERE public_id = ?", String.class,
      transferId)).isEqualTo("SEND_COMPLETED");
    // The run took its ShedLock lock, so another replica waits for it.
    assertThat(jdbcTemplate.queryForList("SELECT name FROM shedlock", String.class))
      .contains("transferConfirmationOverdueTask");
  }

  private boolean alertedOn(String reference) {
    return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT COUNT(*) > 0 FROM transfer WHERE "
      + "idempotency_reference = ? AND overdue_alerted_at IS NOT NULL", Boolean.class, reference));
  }
}
