package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@NoArgsConstructor(access = PRIVATE)
public final class DepositScreeningFixtures {

  public static final String SOME_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING";
  public static final String SOME_DEPOSIT_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  public static final String SOME_TRANSACTION_HASH = "0x5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b22060";
  public static final BigDecimal SOME_AMOUNT = new BigDecimal("250.125");

  public static final DepositScreeningRequest SOME_DEPOSIT_SCREENING_REQUEST = depositScreeningRequestBuilder().build();

  // 250.125 USDT received at an Ethereum Deposit Address; a test changes only what matters to it.
  public static DepositScreeningRequest.DepositScreeningRequestBuilder depositScreeningRequestBuilder() {
    return DepositScreeningRequest.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .asset(Asset.USDT)
      .depositAddress(SOME_DEPOSIT_ADDRESS)
      .transactionHash(SOME_TRANSACTION_HASH)
      .amount(SOME_AMOUNT);
  }

  // compliance-service's decision on the request, under the request's Exchange ID and reference.
  public static DepositScreeningDecision decisionOn(DepositScreeningRequest request, Decision decision) {
    return new DepositScreeningDecision(request.exchangeId(), request.reference(), decision);
  }
}
