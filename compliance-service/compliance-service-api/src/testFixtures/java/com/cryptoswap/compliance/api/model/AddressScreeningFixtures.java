package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class AddressScreeningFixtures {

  public static final String SOME_ADDRESS_SCREENING_REFERENCE = SOME_EXCHANGE_ID + ":REFUND_SCREENING_TRIGGERED:1";

  public static final AddressScreeningRequest SOME_ADDRESS_SCREENING_REQUEST = addressScreeningRequestBuilder().build();

  public static AddressScreeningRequest.AddressScreeningRequestBuilder addressScreeningRequestBuilder() {
    return AddressScreeningRequest.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_ADDRESS_SCREENING_REFERENCE)
      .asset(Asset.USDT)
      .address(SOME_ETH_ADDRESS);
  }

  public static AddressScreeningDecision decisionOn(AddressScreeningRequest request, Decision decision) {
    return new AddressScreeningDecision(request.exchangeId(), request.reference(), decision);
  }
}
