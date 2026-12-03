package com.cryptoswap.ledger.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class PostingFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31");
  public static final UUID SOME_POSTING_ID = UUID.fromString("3c9e7a12-6b4d-4f8a-a1e5-9d2b7c4f0e68");
  public static final String SOME_DEPOSIT_ADDRESS = "bc1qunassigned0deposit0address0for0tests0q8x7k2";

  public static PostingEntry debit(Account account, Asset asset, String amount) {
    return new PostingEntry(account, Side.DEBIT, asset, new BigDecimal(amount));
  }

  public static PostingEntry credit(Account account, Asset asset, String amount) {
    return new PostingEntry(account, Side.CREDIT, asset, new BigDecimal(amount));
  }

  // A deposit of 0.5 BTC received at custody and owed to the Guest; a test changes only what matters to it.
  public static PostingRequestedEvent.PostingRequestedEventBuilder postingRequestedEventBuilder() {
    return PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference("deposit-received:" + SOME_EXCHANGE_ID)
      .description("Deposit received")
      .entries(List.of(
        debit(Account.CUSTODY, Asset.BTC, "0.5"),
        credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5")));
  }

  // A deposit of 0.5 BTC to an address no Exchange holds, received at custody and owed to its unknown sender: no
  // Exchange ID, the Deposit Address instead.
  public static PostingRequestedEvent.PostingRequestedEventBuilder unassignedPostingRequestedEventBuilder() {
    return PostingRequestedEvent.builder()
      .exchangeId(null)
      .depositAddress(SOME_DEPOSIT_ADDRESS)
      .reference("unassigned-deposit-received:" + SOME_DEPOSIT_ADDRESS)
      .description("Unassigned deposit received")
      .entries(List.of(
        debit(Account.CUSTODY, Asset.BTC, "0.5"),
        credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.5")));
  }

  // ledger-service's result for a request it recorded, under the Posting's ID.
  public static PostingProcessedEvent posted(PostingRequestedEvent request) {
    return new PostingProcessedEvent(request.exchangeId(), request.depositAddress(), request.reference(),
      PostingOutcome.POSTED, SOME_POSTING_ID, null);
  }

  // A Posting of the Exchange as ledger-service answers it: the deposit of 0.5 BTC received at custody and owed to
  // the Guest, under the reference given, posted at the time given.
  public static PostingResponse postingResponse(UUID exchangeId, UUID postingId, String reference,
    Instant postedAt) {
    return new PostingResponse(postingId, exchangeId, reference, "Deposit received", postedAt, List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"),
      credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5")));
  }

  // A page of Postings as ledger-service answers it.
  public static PostingPageResponse postingPage(List<PostingResponse> items, int page, int size, long totalItems) {
    return new PostingPageResponse(items, page, size, totalItems);
  }

  // ledger-service's result for a request it refused, with the reason.
  public static PostingProcessedEvent refused(PostingRequestedEvent request, RefusalReason reason) {
    return new PostingProcessedEvent(request.exchangeId(), request.depositAddress(), request.reference(),
      PostingOutcome.REFUSED, null, reason);
  }
}
