package com.cryptoswap.exchange.infrastructure.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_DEPOSIT_RECEIVED_POSTING;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPosting;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.ledger.api.model.Account;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;

class ExchangeEventMapperTest {

  private static final ExchangeEventMapper MAPPER = Mappers.getMapper(ExchangeEventMapper.class);

  @Test
  void shouldMapAStatusChangeToItsContract() {
    // given
    var changedAt = Instant.parse("2026-12-02T11:25:30.123456Z");
    var expected = new ExchangeStatusChangedEvent(SOME_EXCHANGE_ID, ExchangeStatus.VERIFYING, changedAt);

    // when
    var actual = MAPPER.toEvent(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING, changedAt));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAConfirmedDepositToAPostingOfTheAmountAtCustodyOwedToTheGuest() {
    // given
    var event = new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_DEPOSIT_RECEIVED_POSTING);
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldPostEachAssetAsTheLedgerNamesIt(Asset asset) {
    // given
    var event = new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("1.5", asset));
    var expected = depositReceivedPosting(SOME_EXCHANGE_ID, "1.5",
      com.cryptoswap.ledger.api.model.Asset.valueOf(asset.name()));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapARequestedScreeningToTheScreeningRequest() {
    // given
    var event = new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = MAPPER.toScreeningRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_DEPOSIT_SCREENING_REQUEST);
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldScreenEachAssetAsComplianceServiceNamesIt(Asset asset) {
    // given
    var event = new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("1.5", asset));
    var expected = depositScreeningRequest(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "1.5",
      com.cryptoswap.compliance.api.model.Asset.valueOf(asset.name()));

    // when
    var actual = MAPPER.toScreeningRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"BTC,BTC", "ETH,ETH", "USDT,USDT_ERC20", "USDC,USDC_ERC20"})
  void shouldAskCustodyServiceToSweepTheAmountToTheFundingAddress(Asset asset, AssetCode code) {
    // given
    var event = new SweepRequested(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, cryptoAmount("1.5", asset),
      SOME_FUNDING_ADDRESS);

    // when
    var actual = MAPPER.toTransferRequest(event);

    // then
    assertThat(actual).isEqualTo(sweepRequest(SOME_EXCHANGE_ID, code, "1.5", SOME_FUNDING_ADDRESS));
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldAskVenueServiceToWatchTheSweepTransactionInItsAsset(Asset asset) {
    // given
    var event = new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, asset, SOME_SWEEP_HASH);

    // when
    var actual = MAPPER.toWatchRequest(event);

    // then
    assertThat(actual).isEqualTo(watchRequest(SOME_EXCHANGE_ID,
      com.cryptoswap.venue.api.model.Asset.valueOf(asset.name()), SOME_SWEEP_HASH));
  }

  @Test
  void shouldPostTheSweepFromCustodyToTheVenueAndItsFeeAsANetworkFee() {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
      SOME_SWEEP_FEE);

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(sweepPosting(SOME_EXCHANGE_ID,
      com.cryptoswap.ledger.api.model.Asset.BTC, "0.5", com.cryptoswap.ledger.api.model.Asset.BTC, "0.0001"));
  }

  @Test
  void shouldPostTheFeeOfAnErc20SweepInEthSoEachAssetBalances() {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE,
      cryptoAmount("123.45", Asset.USDT), cryptoAmount("0.002", Asset.ETH));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(sweepPosting(SOME_EXCHANGE_ID,
      com.cryptoswap.ledger.api.model.Asset.USDT, "123.45", com.cryptoswap.ledger.api.model.Asset.ETH, "0.002"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "0"})
  void shouldPostOnlyTheMoveWhenNoFeeWasPaid(String fee) {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
      fee.equals("none") ? null : cryptoAmount(fee, Asset.BTC));
    var expected = postingRequestedEventBuilder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_SWEEP_POSTING_REFERENCE)
      .description("Sweep to the Venue")
      .entries(List.of(debit(Account.VENUE, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5"),
        credit(Account.CUSTODY, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}
