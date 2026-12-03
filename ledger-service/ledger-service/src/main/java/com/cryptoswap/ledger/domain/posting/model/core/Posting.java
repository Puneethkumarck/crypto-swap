package com.cryptoswap.ledger.domain.posting.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One balanced entry in the Ledger, recording a single movement of funds. It is append-only: it has no lifecycle,
// so no state machine, status history or ChangeResult. Its debits equal its credits in every Asset it names.
@Builder(toBuilder = true, access = PACKAGE)
public record Posting(
  UUID id,
  UUID publicId,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  String description,
  String fingerprint,
  Instant postedAt,
  List<Entry> entries) {

  public Posting {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A Posting names an Exchange or a Deposit Address");
    }
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(fingerprint, "fingerprint");
    Objects.requireNonNull(postedAt, "postedAt");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    if (entries.size() < 2) {
      throw new IllegalArgumentException("A Posting has at least two entries, got " + entries.size());
    }
    if (!balances(entries)) {
      throw new IllegalArgumentException("A Posting's debits must equal its credits in every Asset");
    }
  }

  // Why the Ledger would refuse this request, or empty when it can be posted.
  public static Optional<RefusalReason> refusalReasonOf(PostingRequest request) {
    if (request.entries().stream().anyMatch(entry -> !CryptoAmount.fitsDecimals(entry.amount(), entry.asset()))) {
      return Optional.of(RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS);
    }
    return balances(toEntries(request)) ? Optional.empty() : Optional.of(RefusalReason.UNBALANCED);
  }

  // A new Posting for a request the Ledger accepts, with time-ordered ids of its own: their text sorts in the order
  // they were made, so the id breaks a tie between Postings made in the same microsecond.
  public static Posting createNew(PostingRequest request, Instant postedAt) {
    refusalReasonOf(request).ifPresent(reason -> {
      throw new IllegalArgumentException("The Ledger refuses this request: " + reason);
    });
    return Posting.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .exchangeId(request.exchangeId())
      .depositAddress(request.depositAddress())
      .reference(request.reference())
      .description(request.description())
      .fingerprint(request.fingerprint())
      .postedAt(postedAt)
      .entries(toEntries(request))
      .build();
  }

  private static List<Entry> toEntries(PostingRequest request) {
    return request.entries().stream()
      .map(entry -> new Entry(entry.account(), entry.side(), new CryptoAmount(entry.amount(), entry.asset())))
      .toList();
  }

  private static boolean balances(List<Entry> entries) {
    Map<Asset, CryptoAmount> debitMinusCredit = new EnumMap<>(Asset.class);
    entries.forEach(entry -> debitMinusCredit.merge(entry.amount().asset(), entry.debitMinusCredit(),
      CryptoAmount::add));
    return debitMinusCredit.values().stream().allMatch(CryptoAmount::isZero);
  }
}
