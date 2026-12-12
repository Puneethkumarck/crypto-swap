package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

public class InvalidRecordWriteOffProvider implements ArgumentsProvider {

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(recordWriteOffBuilder().exchangeId(null).depositAddress(null),
        "A write-off names an Exchange or a Deposit Address"),
      Arguments.of(recordWriteOffBuilder().amount(new CryptoAmount(BigDecimal.ZERO, Asset.BTC)),
        "A write-off's amount is positive, got 0 BTC"),
      Arguments.of(recordWriteOffBuilder().amount(new CryptoAmount(new BigDecimal("-0.01"), Asset.BTC)),
        "A write-off's amount is positive, got -0.01 BTC"),
      Arguments.of(recordWriteOffBuilder().creditedAccount(LedgerAccount.LOSSES),
        "A write-off debits LOSSES and credits another account"),
      Arguments.of(recordWriteOffBuilder().origin(" "), "A write-off's origin is 1 to 128 characters, got 1"),
      Arguments.of(recordWriteOffBuilder().origin("o".repeat(129)),
        "A write-off's origin is 1 to 128 characters, got 129"),
      Arguments.of(recordWriteOffBuilder().reason(""), "A write-off's reason is 1 to 255 characters, got 0"),
      Arguments.of(recordWriteOffBuilder().reason("r".repeat(256)),
        "A write-off's reason is 1 to 255 characters, got 256"),
      Arguments.of(recordWriteOffBuilder().depositAddress(" "),
        "A write-off's Deposit Address is 1 to 128 characters"),
      Arguments.of(recordWriteOffBuilder().depositAddress("a".repeat(129)),
        "A write-off's Deposit Address is 1 to 128 characters"));
  }
}
