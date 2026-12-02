package com.cryptoswap.venue.infrastructure.stream.mapper;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.FEE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.RECIPIENT_ADDRESS;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SETTLED_AT;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_REFUSAL;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.attemptedWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class WithdrawalEventMapperTest {

  private final WithdrawalEventMapper mapper = Mappers.getMapper(WithdrawalEventMapper.class);

  @Test
  void shouldMapACompletedWithdrawalWithItsHashAndFee() {
    // given
    var withdrawal = acceptedWithdrawal();
    var event = (WithdrawalSettled) withdrawal.complete(TRANSACTION_HASH, FEE, SETTLE_CLOCK).event();

    // when
    var contract = mapper.toEvent(event);

    // then
    assertThat(contract).isEqualTo(new WithdrawalSettledEvent(withdrawal.publicId(), withdrawal.exchangeId(),
      withdrawal.idempotencyReference(), new CryptoAmountResponse("0.5", Asset.ETH), RECIPIENT_ADDRESS,
      WithdrawalOutcome.COMPLETED, VENUE_WITHDRAWAL_REFERENCE, TRANSACTION_HASH,
      new CryptoAmountResponse("0.00123", Asset.ETH), null, SETTLED_AT));
  }

  @Test
  void shouldMapARefusedWithdrawalWithItsReason() {
    // given
    var withdrawal = attemptedWithdrawal();
    var event = (WithdrawalSettled) withdrawal.failSend(SOME_REFUSAL, SETTLE_CLOCK).event();

    // when
    var contract = mapper.toEvent(event);

    // then
    assertThat(contract).isEqualTo(new WithdrawalSettledEvent(withdrawal.publicId(), withdrawal.exchangeId(),
      withdrawal.idempotencyReference(), new CryptoAmountResponse("0.5", Asset.ETH), RECIPIENT_ADDRESS,
      WithdrawalOutcome.FAILED, null, null, null, SOME_REFUSAL, SETTLED_AT));
  }
}
