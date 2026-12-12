package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_UNASSIGNED_DEPOSIT_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;

public class InvalidRecipientAddressScreeningRequestProvider implements ArgumentsProvider {

  private static final String NOT_AN_ADDRESS = "must be an address on the network of the asset";
  private static final String NOT_ONE_SUBJECT = "must name exactly one of exchangeId and unassignedDepositId";

  @Override
  @SuppressWarnings("NullAway") // a missing field is what these requests are made of
  public Stream<? extends Arguments> provideArguments(ExtensionContext context) {
    return Stream.of(
      Arguments.of(recipientAddressScreeningRequestBuilder().exchangeId(null).build(), "exchangeId",
        NOT_ONE_SUBJECT),
      Arguments.of(recipientAddressScreeningRequestBuilder().unassignedDepositId(SOME_UNASSIGNED_DEPOSIT_ID).build(),
        "exchangeId", NOT_ONE_SUBJECT),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(null).build(), "asset", "must not be null"),
      Arguments.of(recipientAddressScreeningRequestBuilder().reference(null).build(), "reference",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().reference(" ").build(), "reference",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().reference("r".repeat(129)).build(), "reference",
        "size must be between 0 and 128"),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(null).build(), "address",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(" ").build(), "address",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(Asset.BTC).address("not-an-address").build(),
        "address", NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(Asset.BTC).address(SOME_ETH_ADDRESS).build(),
        "address", NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(Asset.USDT).address(SOME_BTC_ADDRESS).build(),
        "address", NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(SOME_ETH_ADDRESS + " ").build(), "address",
        NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(Asset.BTC).address(" " + SOME_BTC_ADDRESS).build(),
        "address", NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(SOME_ETH_ADDRESS + "0").build(), "address",
        NOT_AN_ADDRESS),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(Asset.BTC).address("Bc1" + SOME_BTC_ADDRESS
        .substring(3)).build(), "address", NOT_AN_ADDRESS));
  }
}
