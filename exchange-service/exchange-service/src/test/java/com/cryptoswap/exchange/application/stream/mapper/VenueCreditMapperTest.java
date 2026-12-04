package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.venue.api.model.DepositWatchContractFixtures.creditedFor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class VenueCreditMapperTest {

  private static final DepositCreditedEvent CREDIT = creditedFor(watchRequest(SOME_EXCHANGE_ID, Asset.BTC,
    SOME_SWEEP_HASH), "0.5");

  private final VenueCreditMapper mapper = Mappers.getMapper(VenueCreditMapper.class);

  @Test
  void shouldMapACreditToTheDomain() {
    // when
    var actual = mapper.toDomain(CREDIT);

    // then
    assertThat(actual).isEqualTo(new VenueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE));
  }

  @Test
  void shouldRefuseACreditWithNoExchangeId() {
    // given
    var credit = new DepositCreditedEvent(CREDIT.depositWatchId(), null, CREDIT.idempotencyReference(),
      CREDIT.asset(), CREDIT.transactionHash(), CREDIT.amount(), CREDIT.creditedAt());

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(credit))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A credit report has no Exchange ID");
  }

  @Test
  void shouldRefuseACreditWithNoReference() {
    // given
    var credit = new DepositCreditedEvent(CREDIT.depositWatchId(), CREDIT.exchangeId(), null, CREDIT.asset(),
      CREDIT.transactionHash(), CREDIT.amount(), CREDIT.creditedAt());

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(credit))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A credit report has no reference");
  }
}
