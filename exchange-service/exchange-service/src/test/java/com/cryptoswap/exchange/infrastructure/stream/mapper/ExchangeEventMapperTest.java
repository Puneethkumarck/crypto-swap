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
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
}
