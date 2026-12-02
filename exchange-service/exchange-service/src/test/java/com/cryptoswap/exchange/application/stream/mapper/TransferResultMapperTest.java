package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class TransferResultMapperTest {

  private static final RequestTransferCommand BTC_SWEEP = sweepRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.5",
    SOME_FUNDING_ADDRESS);

  private final TransferResultMapper mapper = Mappers.getMapper(TransferResultMapper.class);

  @Test
  void shouldMapACompletedResultWithItsHashAndFee() {
    // given
    var result = completed(BTC_SWEEP, SOME_SWEEP_HASH, new BigDecimal("0.0001"), AssetCode.BTC);

    // when
    var actual = mapper.toDomain(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, COMPLETED_SWEEP));
  }

  @Test
  void shouldMapTheFeeOfAnErc20SweepInEth() {
    // given
    var usdtSweep = sweepRequest(SOME_EXCHANGE_ID, AssetCode.USDT_ERC20, "100", SOME_FUNDING_ADDRESS);
    var result = completed(usdtSweep, "0x" + SOME_SWEEP_HASH, new BigDecimal("0.002"), AssetCode.ETH);

    // when
    var actual = mapper.toDomain(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE,
      new TransferResult(TransferOutcome.COMPLETED, "0x" + SOME_SWEEP_HASH,
        new CryptoAmount(new BigDecimal("0.002"), Asset.ETH))));
  }

  @Test
  void shouldMapAFailedResult() {
    // given
    var result = failed(BTC_SWEEP, "400 InsufficientBalance");

    // when
    var actual = mapper.toDomain(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP));
  }

  @Test
  void shouldRefuseAResultWithNoReference() {
    // given
    var result = withReference(completed(BTC_SWEEP, SOME_SWEEP_HASH, null, null), null);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A transfer result has no reference");
  }

  @Test
  void shouldRefuseACompletedResultWithoutAHash() {
    // given
    var result = completed(BTC_SWEEP, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed transfer has a transaction hash");
  }

  @Test
  void shouldRefuseAFeeWithoutItsAsset() {
    // given
    var result = completed(BTC_SWEEP, SOME_SWEEP_HASH, new BigDecimal("0.0001"), null);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer result's network fee and its Asset come together");
  }

  private static TransferSettledEvent withReference(TransferSettledEvent event, String reference) {
    return new TransferSettledEvent(event.transferId(), reference, event.purpose(), event.exchangeId(),
      event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(), event.depositAddress(),
      event.outcome(), event.vendorTransferId(), event.transactionHash(), event.networkFee(), event.networkFeeAsset(),
      event.failureReason(), event.settledAt());
  }
}
