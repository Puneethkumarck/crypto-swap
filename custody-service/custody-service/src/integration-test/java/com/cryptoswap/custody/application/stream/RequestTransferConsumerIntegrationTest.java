package com.cryptoswap.custody.application.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.SOME_VENUE_ADDRESS;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressCommandHandler;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferService;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The requestTransfer binding (ADR-0014): a valid command reaches the domain mapped; a transient
// failure is tried five times in all, then dead-lettered; a failure that cannot pass and an
// invalid command are dead-lettered at once.
class RequestTransferConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(30);

  // The domain is replaced only here and in ReleaseDepositAddressConsumerIntegrationTest, with the
  // same mocks so both share one context, to make it fail on demand.
  @MockitoBean
  private TransferService transferService;

  @MockitoBean
  private DepositAddressCommandHandler depositAddressHandler;

  private final KafkaTopicWriter commands;
  private final String bootstrapServers;
  private KafkaTopicReader deadLetters;

  @Autowired
  RequestTransferConsumerIntegrationTest(ObjectMapper objectMapper, KafkaConnectionDetails kafka) {
    super(objectMapper);
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.commands = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void openReader() {
    deadLetters = new KafkaTopicReader(bootstrapServers,
      CustodyTopics.TRANSFER_REQUESTS + CustodyTopics.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeReader() {
    deadLetters.close();
  }

  @Test
  void shouldHandTheDomainTheMappedRequest() {
    // given
    var command = aSweep();

    // when
    send(command);

    // then
    then(transferService).should(timeout(WAIT.toMillis())).handle(requestOf(command));
  }

  @Test
  void shouldTryATransientFailureFiveTimesThenDeadLetterIt() {
    // given
    var command = aSweep();
    willThrow(TransferRaceException.inProgress(command.idempotencyReference()))
      .given(transferService).handle(requestOf(command));

    // when
    send(command);

    // then
    assertThat(deadLetterArrives(command)).isTrue();
    then(transferService).should(times(5)).handle(requestOf(command));
  }

  @Test
  void shouldDeadLetterAFailureThatCannotPassWithoutTryingAgain() {
    // given
    var command = aSweep();
    willThrow(IdempotencyException.referenceUsedForAnotherTransfer(command.idempotencyReference()))
      .given(transferService).handle(requestOf(command));

    // when
    send(command);

    // then
    assertThat(deadLetterArrives(command)).isTrue();
    then(transferService).should(times(1)).handle(requestOf(command));
  }

  @Test
  void shouldDeadLetterAnInvalidCommandWithoutReachingTheDomain() {
    // given
    var command = requestTransferCommandBuilder().idempotencyReference("").exchangeId(UUID.randomUUID()).build();

    // when
    send(command);

    // then
    assertThat(deadLetterArrives(command)).isTrue();
    then(transferService).shouldHaveNoInteractions();
  }

  private static RequestTransferCommand aSweep() {
    var exchangeId = UUID.randomUUID();
    return requestTransferCommandBuilder().idempotencyReference("sweep-" + exchangeId).exchangeId(exchangeId)
      .build();
  }

  private static RequestTransfer requestOf(RequestTransferCommand command) {
    return new RequestTransfer(command.idempotencyReference(), TransferPurpose.SWEEP_TO_VENUE, command.exchangeId(),
      CryptoAmount.of("0.5", Asset.ETH), SOME_VENUE_ADDRESS, null, null);
  }

  private void send(RequestTransferCommand command) {
    commands.send(CustodyTopics.TRANSFER_REQUESTS, String.valueOf(command.exchangeId()), command);
  }

  private boolean deadLetterArrives(RequestTransferCommand command) {
    var key = String.valueOf(command.exchangeId());
    return deadLetters.read(1, WAIT).stream().anyMatch(record -> key.equals(record.key()));
  }
}
