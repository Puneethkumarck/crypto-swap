package com.cryptoswap.compliance.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class RecipientAddressScreeningFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10");
  public static final String SOME_ETH_ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  public static final String SOME_BTC_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  public static final String SOME_SCREENING_REFERENCE = SOME_EXCHANGE_ID + ":RECIPIENT_ADDRESS";
  public static final UUID SOME_UNASSIGNED_DEPOSIT_ID = UUID.fromString("7c2e9f41-3b6a-4d8e-a1f0-5e9b2c7d4a63");
  public static final String SOME_DEPOSIT_SCREENING_REFERENCE = SOME_UNASSIGNED_DEPOSIT_ID
    + ":RETURN_DESTINATION:U0123456789abcdef";

  public static final RecipientAddressScreeningRequest SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST = recipientAddressScreeningRequestBuilder()
    .build();

  public static final RecipientAddressScreeningRequest SOME_DEPOSIT_ADDRESS_SCREENING_REQUEST = recipientAddressScreeningRequestBuilder()
    .exchangeId(null)
    .unassignedDepositId(SOME_UNASSIGNED_DEPOSIT_ID)
    .asset(Asset.BTC)
    .address(SOME_BTC_ADDRESS)
    .reference(SOME_DEPOSIT_SCREENING_REFERENCE)
    .build();

  public static RecipientAddressScreeningRequest.RecipientAddressScreeningRequestBuilder recipientAddressScreeningRequestBuilder() {
    return RecipientAddressScreeningRequest.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .asset(Asset.USDT)
      .address(SOME_ETH_ADDRESS)
      .reference(SOME_SCREENING_REFERENCE);
  }
}
