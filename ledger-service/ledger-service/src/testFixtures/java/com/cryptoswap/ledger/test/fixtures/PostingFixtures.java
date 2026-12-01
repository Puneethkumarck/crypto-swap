package com.cryptoswap.ledger.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import com.cryptoswap.ledger.domain.posting.model.core.RequestedEntry;
import com.cryptoswap.ledger.domain.posting.model.core.Side;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class PostingFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31");
  public static final String SOME_REFERENCE = "deposit-received:" + SOME_EXCHANGE_ID;
  public static final Instant SOME_TIME = Instant.parse("2026-12-01T10:15:30.123456Z");

  public static RequestedEntry debit(Account account, Asset asset, String amount) {
    return new RequestedEntry(account, Side.DEBIT, asset, new BigDecimal(amount));
  }

  public static RequestedEntry credit(Account account, Asset asset, String amount) {
    return new RequestedEntry(account, Side.CREDIT, asset, new BigDecimal(amount));
  }

  // A deposit of 0.5 BTC received at custody and owed to the Guest; a test changes only what matters to it.
  public static PostingRequestBuilder postingRequestBuilder() {
    return postingRequest()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .description("Deposit received")
      .entries(List.of(debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5")));
  }

  public static Posting postingOf(PostingRequest request) {
    return Posting.createNew(request, SOME_TIME);
  }

  @Builder(builderMethodName = "postingRequest", builderClassName = "PostingRequestBuilder")
  private static PostingRequest newPostingRequest(UUID exchangeId, String reference, String description,
    List<RequestedEntry> entries) {
    return new PostingRequest(exchangeId, reference, description, entries);
  }
}
