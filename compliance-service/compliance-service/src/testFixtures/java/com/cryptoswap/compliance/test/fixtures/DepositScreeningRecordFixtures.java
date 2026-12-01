package com.cryptoswap.compliance.test.fixtures;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_AMOUNT;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_REFERENCE;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

// The domain side of the api module's DepositScreeningFixtures: the same deposit of 250.125 USDT.
@NoArgsConstructor(access = PRIVATE)
public final class DepositScreeningRecordFixtures {

  public static final DepositTransaction SOME_DEPOSIT_TRANSACTION = new DepositTransaction(SOME_DEPOSIT_ADDRESS,
    SOME_TRANSACTION_HASH, new CryptoAmount(SOME_AMOUNT, Asset.USDT));

  public static final DepositScreeningRequestedEvent SOME_DEPOSIT_SCREENING_REQUESTED = new DepositScreeningRequestedEvent(
    SOME_EXCHANGE_ID, SOME_REFERENCE, SOME_DEPOSIT_TRANSACTION);

  public static final DepositScreening SOME_DEPOSIT_SCREENING = depositScreeningBuilder().build();

  // A flagged deposit, held; each build has ids of its own.
  public static DepositScreeningBuilder depositScreeningBuilder() {
    return newDepositScreening()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .transaction(SOME_DEPOSIT_TRANSACTION)
      .result(ScreeningResult.FLAGGED)
      .decision(Decision.HOLD)
      .screenedAt(SOME_SCREENED_AT);
  }

  // The aggregate's own builder is package-private, so a fixture builds through its public factory.
  @Builder(builderMethodName = "newDepositScreening", builderClassName = "DepositScreeningBuilder")
  private static DepositScreening depositScreening(UUID exchangeId, String reference, DepositTransaction transaction,
    ScreeningResult result, Decision decision, Instant screenedAt) {
    return DepositScreening.createNew(exchangeId, reference, transaction, result, decision, screenedAt);
  }
}
