package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

public class TransferHashProvider implements ArgumentsProvider {

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      transfer("sweep", SweepFixtures::sweptExchange, SOME_SWEEP_HASH),
      transfer("payout", PayoutFixtures::paidOutExchange, SOME_PAYOUT_HASH),
      transfer("move to the holding wallet", HoldingFixtures::holdingMovedExchange, SOME_HOLDING_MOVE_HASH),
      transfer("refund", RefundFixtures::refundedExchange, SOME_REFUND_HASH),
      transfer("refund from the holding wallet", HoldingFixtures::holdingRefundedExchange,
        SOME_HOLDING_REFUND_HASH),
      transfer("move before a refund from the holding wallet", HoldingFixtures::holdingRefundedExchange,
        SOME_HOLDING_MOVE_HASH),
      transfer("return from the Venue", RecoveryFixtures::returnPostedExchange, SOME_RETURN_HASH))
      .flatMap(Function.identity());
  }

  private static Stream<Arguments> transfer(String name, Supplier<Exchange> exchange, String hash) {
    return Stream.of(Arguments.of(Named.of(name, exchange), hash),
      Arguments.of(Named.of(name + " in upper case", exchange), hash.toUpperCase(Locale.ROOT)));
  }
}
