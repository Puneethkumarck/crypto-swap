package com.cryptoswap.compliance.test.fixtures;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.NoArgsConstructor;
import java.time.Instant;

@NoArgsConstructor(access = PRIVATE)
public final class AddressScreeningFixtures {

  public static final Instant SOME_SCREENED_AT = Instant.parse("2026-11-30T10:15:30.123456Z");

  public static final AddressScreening SOME_ADDRESS_SCREENING = addressScreeningBuilder().build();

  // A flagged USDT payout address, refused; each call has an id of its own.
  public static AddressScreening.AddressScreeningBuilder addressScreeningBuilder() {
    return AddressScreening.builder()
      .id(UuidCreator.getTimeBased())
      .exchangeId(SOME_EXCHANGE_ID)
      .asset(Asset.USDT)
      .address(SOME_ETH_ADDRESS)
      .result(ScreeningResult.FLAGGED)
      .decision(Decision.REFUSE)
      .screenedAt(SOME_SCREENED_AT);
  }

  // The same screening of a Bitcoin payout address.
  public static AddressScreening.AddressScreeningBuilder btcAddressScreeningBuilder() {
    return addressScreeningBuilder().asset(Asset.BTC).address(SOME_BTC_ADDRESS);
  }
}
