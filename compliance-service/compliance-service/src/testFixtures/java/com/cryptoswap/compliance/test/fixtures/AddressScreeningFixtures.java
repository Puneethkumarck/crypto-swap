package com.cryptoswap.compliance.test.fixtures;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class AddressScreeningFixtures {

  public static final Instant SOME_SCREENED_AT = Instant.parse("2026-11-30T10:15:30.123456Z");

  public static final AddressScreening SOME_ADDRESS_SCREENING = addressScreeningBuilder().build();

  public static final AddressScreeningRequestedEvent SOME_ADDRESS_SCREENING_REQUESTED = new AddressScreeningRequestedEvent(
    SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, Asset.USDT, SOME_ETH_ADDRESS);

  public static AddressScreeningBuilder addressScreeningBuilder() {
    return newAddressScreening()
      .reference(SOME_SCREENING_REFERENCE)
      .exchangeId(SOME_EXCHANGE_ID)
      .asset(Asset.USDT)
      .address(SOME_ETH_ADDRESS)
      .result(ScreeningResult.FLAGGED)
      .decision(Decision.REFUSE)
      .screenedAt(SOME_SCREENED_AT);
  }

  public static AddressScreeningBuilder btcAddressScreeningBuilder() {
    return addressScreeningBuilder().asset(Asset.BTC).address(SOME_BTC_ADDRESS);
  }

  @Builder(builderMethodName = "newAddressScreening", builderClassName = "AddressScreeningBuilder")
  private static AddressScreening addressScreening(String reference, UUID exchangeId, Asset asset, String address,
    ScreeningResult result, Decision decision, Instant screenedAt) {
    return AddressScreening.createNew(reference, ScreeningSubject.exchange(exchangeId), asset, address, result,
      decision, screenedAt);
  }
}
