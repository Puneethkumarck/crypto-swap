package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FAILURE_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

// custody-service's transfer result: an Exchange's sweep (#24) and the return of an unassigned deposit (#44). A result
// that lacks a field the domain needs fails here, so the consumer dead-letters it at once.
class TransferResultMapperTest {

  private static final RequestTransferCommand BTC_SWEEP = sweepRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.5",
    SOME_FUNDING_ADDRESS);
  private static final String REFERENCE = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS)
    + ":RETURN_TRIGGERED:1";
  private static final Instant SOME_SETTLED_AT = Instant.parse("2026-12-03T10:00:00Z");

  private final TransferResultMapper mapper = Mappers.getMapper(TransferResultMapper.class);

  @Test
  void shouldMapACompletedSweepWithItsHashAndFee() {
    // given
    var result = completed(BTC_SWEEP, SOME_SWEEP_HASH, new BigDecimal("0.0001"), AssetCode.BTC);

    // when
    var actual = mapper.toTransferSettled(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, COMPLETED_SWEEP));
  }

  @Test
  void shouldMapTheFeeOfAnErc20SweepInEth() {
    // given
    var usdtSweep = sweepRequest(SOME_EXCHANGE_ID, AssetCode.USDT_ERC20, "100", SOME_FUNDING_ADDRESS);
    var result = completed(usdtSweep, "0x" + SOME_SWEEP_HASH, new BigDecimal("0.002"), AssetCode.ETH);

    // when
    var actual = mapper.toTransferSettled(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE,
      new TransferResult(com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome.COMPLETED,
        "0x" + SOME_SWEEP_HASH,
        new CryptoAmount(new BigDecimal("0.002"), Asset.ETH))));
  }

  @Test
  void shouldMapAFailedSweep() {
    // given
    var result = failed(BTC_SWEEP, "400 InsufficientBalance");

    // when
    var actual = mapper.toTransferSettled(result);

    // then
    assertThat(actual).isEqualTo(new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP));
  }

  @Test
  void shouldRefuseASweepResultWithNoReference() {
    // given
    var result = withReference(completed(BTC_SWEEP, SOME_SWEEP_HASH, null, null), null);

    // when / then
    assertThatThrownBy(() -> mapper.toTransferSettled(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A transfer result has no reference");
  }

  @Test
  void shouldRefuseACompletedSweepWithoutAHash() {
    // given
    var result = completed(BTC_SWEEP, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toTransferSettled(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed transfer has a transaction hash");
  }

  @Test
  void shouldRefuseASweepFeeWithoutItsAsset() {
    // given
    var result = completed(BTC_SWEEP, SOME_SWEEP_HASH, new BigDecimal("0.0001"), null);

    // when / then
    assertThatThrownBy(() -> mapper.toTransferSettled(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer result's network fee and its Asset come together");
  }

  private static TransferSettledEvent withReference(TransferSettledEvent event, String reference) {
    return new TransferSettledEvent(event.transferId(), reference, event.purpose(), event.exchangeId(),
      event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(), event.depositAddress(),
      event.outcome(), event.vendorTransferId(), event.transactionHash(), event.networkFee(), event.networkFeeAsset(),
      event.failureReason(), event.settledAt());
  }

  @Test
  void shouldMapACompletedReturnWithItsHashAndFee() {
    // given
    var result = settled(REFERENCE, TransferOutcome.COMPLETED, RETURN_HASH, new BigDecimal("0.00004"),
      AssetCode.BTC, null);

    // when
    var actual = mapper.toUnassignedDepositReturnSettled(result);

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH,
      new CryptoAmount(new BigDecimal("0.00004"), Asset.BTC), null));
  }

  @Test
  void shouldMapATokenReturnsFeeInEth() {
    // given
    var result = settled(REFERENCE, TransferOutcome.COMPLETED, RETURN_HASH, new BigDecimal("0.002"), AssetCode.ETH,
      null);

    // when
    var actual = mapper.toUnassignedDepositReturnSettled(result);

    // then
    assertThat(actual.networkFee()).isEqualTo(new CryptoAmount(new BigDecimal("0.002"), Asset.ETH));
  }

  @Test
  void shouldMapACompletedReturnWithNoFee() {
    // given
    var result = settled(REFERENCE, TransferOutcome.COMPLETED, RETURN_HASH, null, null, null);

    // when
    var actual = mapper.toUnassignedDepositReturnSettled(result);

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, null, null));
  }

  @Test
  void shouldMapAFailedReturnWithItsReason() {
    // given
    var result = settled(REFERENCE, TransferOutcome.FAILED, null, null, null, FAILURE_REASON);

    // when
    var actual = mapper.toUnassignedDepositReturnSettled(result);

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositReturnSettled(REFERENCE, false, null, null, FAILURE_REASON));
  }

  @Test
  void shouldMapAFailedSendThatPaidAFee() {
    // given
    var result = settled(REFERENCE, TransferOutcome.FAILED, RETURN_HASH, new BigDecimal("0.00004"), AssetCode.BTC,
      FAILURE_REASON);

    // when
    var actual = mapper.toUnassignedDepositReturnSettled(result);

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositReturnSettled(REFERENCE, false, RETURN_HASH,
      new CryptoAmount(new BigDecimal("0.00004"), Asset.BTC), FAILURE_REASON));
  }

  @Test
  void shouldRefuseACompletedReturnWithNoHash() {
    // given
    var result = settled(REFERENCE, TransferOutcome.COMPLETED, null, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassignedDepositReturnSettled(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed return has a transaction hash");
  }

  @Test
  void shouldRefuseAFailedReturnWithNoReason() {
    // given
    var result = settled(REFERENCE, TransferOutcome.FAILED, null, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassignedDepositReturnSettled(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A failed return has a reason");
  }

  @Test
  void shouldRefuseAReturnResultWithNoReference() {
    // given
    var result = settled(null, TransferOutcome.COMPLETED, RETURN_HASH, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassignedDepositReturnSettled(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A transfer result has no reference");
  }

  @Test
  void shouldRefuseAReturnResultWithNoOutcome() {
    // given
    var result = settled(REFERENCE, null, RETURN_HASH, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassignedDepositReturnSettled(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A transfer result has no outcome");
  }

  @Test
  void shouldRefuseAFeeWithNoAsset() {
    // given
    var result = settled(REFERENCE, TransferOutcome.COMPLETED, RETURN_HASH, new BigDecimal("0.00004"), null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassignedDepositReturnSettled(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A transfer result's fee has no Asset");
  }

  @ParameterizedTest
  @CsvSource({"BTC,BTC", "ETH,ETH", "USDT_ERC20,USDT", "USDC_ERC20,USDC"})
  void shouldMapEachCustodyAssetToOurs(AssetCode code, Asset asset) {
    // when
    var actual = mapper.toDomain(code);

    // then
    assertThat(actual).isEqualTo(asset);
  }

  // The contract types its fields as required but nothing enforces it on the wire, so a test can leave any out.
  @SuppressWarnings("DataFlowIssue")
  private static TransferSettledEvent settled(@Nullable String reference, @Nullable TransferOutcome outcome,
    @Nullable String hash, @Nullable BigDecimal fee, @Nullable AssetCode feeAsset, @Nullable String failureReason) {
    return new TransferSettledEvent(UUID.randomUUID(), reference, TransferPurpose.RETURN_DEPOSIT, null, AssetCode.BTC,
      new BigDecimal("0.00995"), RETURN_ADDRESS, SOME_TRANSFER_ID, UNASSIGNED_ADDRESS, outcome, "vendor-transfer-1",
      hash, fee, feeAsset, failureReason, SOME_SETTLED_AT);
  }
}
