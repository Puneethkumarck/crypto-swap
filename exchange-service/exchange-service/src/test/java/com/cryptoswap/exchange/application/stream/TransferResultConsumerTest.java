package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.stream.mapper.TransferResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// A result with an Exchange ID goes to the Exchange's Workflow (#24); the return of a deposit no Exchange holds goes to
// its unassigned deposit (#44); any other transfer result is skipped.
@ExtendWith(MockitoExtension.class)
class TransferResultConsumerTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final String REFERENCE = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS)
    + ":RETURN_TRIGGERED:1";

  @Mock
  private EventHandler<TransferSettled> exchangeHandler;

  @Mock
  private EventHandler<UnassignedDepositReturnSettled> handler;

  private TransferResultConsumer consumer;

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @BeforeEach
  void setUp() {
    consumer = new TransferResultConsumer(FACTORY.getValidator(), exchangeHandler, handler,
      Mappers.getMapper(TransferResultMapper.class));
  }

  @Test
  void shouldSettleTheReturnOfADepositNoExchangeHolds() {
    // when
    consumer.accept(result(TransferPurpose.RETURN_DEPOSIT, null));

    // then
    then(handler).should().handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, null, null));
    then(exchangeHandler).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(TransferPurpose.class)
  void shouldHandAResultWithAnExchangeIdToTheExchange(TransferPurpose purpose) {
    // when
    consumer.accept(result(purpose, SOME_EXCHANGE_ID));

    // then
    then(exchangeHandler).should().handle(new TransferSettled(SOME_EXCHANGE_ID, REFERENCE, new TransferResult(
      com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome.COMPLETED, RETURN_HASH, null)));
    then(handler).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(value = TransferPurpose.class, names = "RETURN_DEPOSIT", mode = EnumSource.Mode.EXCLUDE)
  void shouldSkipATransferOfAnotherPurpose(TransferPurpose purpose) {
    // when
    consumer.accept(result(purpose, null));

    // then
    then(handler).shouldHaveNoInteractions();
    then(exchangeHandler).shouldHaveNoInteractions();
  }

  private static TransferSettledEvent result(TransferPurpose purpose, @Nullable UUID exchangeId) {
    return new TransferSettledEvent(UUID.randomUUID(), REFERENCE, purpose, exchangeId, AssetCode.BTC,
      new BigDecimal("0.00995"), RETURN_ADDRESS, SOME_TRANSFER_ID, UNASSIGNED_ADDRESS, TransferOutcome.COMPLETED,
      "vendor-transfer-1", RETURN_HASH, null, null, null, Instant.parse("2026-12-03T10:00:00Z"));
  }
}
