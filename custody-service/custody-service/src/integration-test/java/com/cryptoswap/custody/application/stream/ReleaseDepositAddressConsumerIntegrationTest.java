package com.cryptoswap.custody.application.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressCommandHandler;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import com.cryptoswap.custody.domain.transfer.TransferService;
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
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The releaseDepositAddress binding (ADR-0014): a valid command reaches the domain mapped; a
// transient failure is tried three times in all, then dead-lettered; an invalid command is
// dead-lettered without reaching the domain.
class ReleaseDepositAddressConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(30);

  // The same mocks as RequestTransferConsumerIntegrationTest, so both share one context.
  @MockitoBean
  private TransferService transferService;

  @MockitoBean
  private DepositAddressCommandHandler depositAddressHandler;

  private final KafkaTopicWriter commands;
  private final String bootstrapServers;
  private KafkaTopicReader deadLetters;

  @Autowired
  ReleaseDepositAddressConsumerIntegrationTest(ObjectMapper objectMapper, KafkaConnectionDetails kafka) {
    super(objectMapper);
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.commands = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void openReader() {
    deadLetters = new KafkaTopicReader(bootstrapServers,
      CustodyTopics.DEPOSIT_ADDRESS_RELEASES + CustodyTopics.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeReader() {
    deadLetters.close();
  }

  @Test
  void shouldHandTheDomainTheMappedRelease() {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    send(exchangeId.toString(), new ReleaseDepositAddressCommand(exchangeId));

    // then
    then(depositAddressHandler).should(timeout(WAIT.toMillis())).handle(new ReleaseDepositAddress(exchangeId));
  }

  @Test
  void shouldTryATransientFailureThreeTimesThenDeadLetterIt() {
    // given
    var exchangeId = UUID.randomUUID();
    willThrow(new QueryTimeoutException("the database is slow"))
      .given(depositAddressHandler).handle(new ReleaseDepositAddress(exchangeId));

    // when
    send(exchangeId.toString(), new ReleaseDepositAddressCommand(exchangeId));

    // then
    assertThat(deadLetterArrives(exchangeId.toString())).isTrue();
    then(depositAddressHandler).should(times(3)).handle(new ReleaseDepositAddress(exchangeId));
  }

  @Test
  void shouldDeadLetterAReleaseWithoutAnExchangeWithoutReachingTheDomain() {
    // given
    var key = UUID.randomUUID().toString();

    // when
    commands.sendRaw(CustodyTopics.DEPOSIT_ADDRESS_RELEASES, key, "{}");

    // then
    assertThat(deadLetterArrives(key)).isTrue();
    then(depositAddressHandler).shouldHaveNoInteractions();
  }

  private void send(String key, ReleaseDepositAddressCommand command) {
    commands.send(CustodyTopics.DEPOSIT_ADDRESS_RELEASES, key, command);
  }

  private boolean deadLetterArrives(String key) {
    return deadLetters.read(1, WAIT).stream().anyMatch(record -> key.equals(record.key()));
  }
}
