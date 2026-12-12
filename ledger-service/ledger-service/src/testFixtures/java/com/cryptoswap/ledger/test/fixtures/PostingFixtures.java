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
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class PostingFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31");
  public static final String SOME_REFERENCE = "deposit-received:" + SOME_EXCHANGE_ID;
  public static final String SOME_DEPOSIT_ADDRESS = "bc1qunassigned0deposit0address0for0tests0q8x7k2";
  public static final Instant SOME_TIME = Instant.parse("2026-12-01T10:15:30.123456Z");

  public static RequestedEntry debit(Account account, Asset asset, String amount) {
    return new RequestedEntry(account, Side.DEBIT, asset, new BigDecimal(amount));
  }

  public static RequestedEntry credit(Account account, Asset asset, String amount) {
    return new RequestedEntry(account, Side.CREDIT, asset, new BigDecimal(amount));
  }

  public static PostingRequestBuilder postingRequestBuilder() {
    return postingRequest()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .description("Deposit received")
      .entries(List.of(debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5")));
  }

  public static PostingRequestBuilder unassignedPostingRequestBuilder() {
    return postingRequest()
      .exchangeId(null)
      .depositAddress(SOME_DEPOSIT_ADDRESS)
      .reference("unassigned-deposit-received:" + SOME_DEPOSIT_ADDRESS)
      .description("Unassigned deposit received")
      .entries(List.of(debit(Account.CUSTODY, Asset.BTC, "0.5"),
        credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.5")));
  }

  public static PostingRequestBuilder writeOffPostingRequestBuilder() {
    return postingRequest()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference("write-off:" + SOME_EXCHANGE_ID)
      .description("Deposit dropped after its return was sent")
      .entries(List.of(debit(Account.LOSSES, Asset.BTC, "0.01"), credit(Account.CUSTODY, Asset.BTC, "0.01")));
  }

  public static Posting postingOf(PostingRequest request) {
    return Posting.createNew(request, SOME_TIME);
  }

  @Builder(builderMethodName = "postingRequest", builderClassName = "PostingRequestBuilder")
  private static PostingRequest newPostingRequest(@Nullable UUID exchangeId, @Nullable String depositAddress,
    String reference, String description, List<RequestedEntry> entries) {
    return new PostingRequest(exchangeId, depositAddress, reference, description, entries);
  }
}
