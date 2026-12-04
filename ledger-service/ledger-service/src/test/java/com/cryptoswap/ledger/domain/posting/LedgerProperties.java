package com.cryptoswap.ledger.domain.posting;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.AccountBalance;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import com.cryptoswap.ledger.domain.posting.model.core.RefusalReason;
import com.cryptoswap.ledger.domain.posting.model.core.RequestedEntry;
import com.cryptoswap.ledger.domain.posting.model.core.Side;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// The Ledger's rule, tried on random Postings: a Posting is accepted exactly when it balances per Asset, and the
// Ledger built from accepted Postings nets to zero in every Asset.
class LedgerProperties {

  private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

  @Property
  void shouldAcceptARequestExactlyWhenItBalancesPerAsset(@ForAll("anyEntries") List<RequestedEntry> entries) {
    // given
    var request = requestOf(entries);

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    if (balancesPerAsset(entries)) {
      assertThat(actual).isEmpty();
    } else {
      assertThat(actual).contains(RefusalReason.UNBALANCED);
    }
  }

  @Property
  void shouldAcceptEveryBalancedRequest(@ForAll("balancedEntries") List<RequestedEntry> entries) {
    // when
    var actual = Posting.refusalReasonOf(requestOf(entries));

    // then
    assertThat(actual).isEmpty();
  }

  @Property
  void shouldRefuseABalancedRequestWithOneAmountRaised(@ForAll("balancedEntries") List<RequestedEntry> entries,
    @ForAll("smallestUnits") int units, @ForAll("indexSeed") int seed) {
    // given
    var changed = new ArrayList<>(entries);
    var index = Math.floorMod(seed, changed.size());
    var entry = changed.get(index);
    var step = BigDecimal.ONE.movePointLeft(entry.asset().decimals()).multiply(BigDecimal.valueOf(units));
    changed.set(index, new RequestedEntry(entry.account(), entry.side(), entry.asset(), entry.amount().add(step)));

    // when
    var actual = Posting.refusalReasonOf(requestOf(changed));

    // then
    assertThat(actual).contains(RefusalReason.UNBALANCED);
  }

  @Property
  void shouldNetToZeroInEveryAssetAfterAcceptedPostings(
    @ForAll @Size(min = 1, max = 20) List<@From("balancedEntries") List<RequestedEntry>> postings) {
    // given
    Map<String, BigDecimal> debitMinusCredit = new HashMap<>();
    for (var entries : postings) {
      var posting = Posting.createNew(requestOf(entries), NOW);
      posting.entries().forEach(entry -> debitMinusCredit.merge(entry.account() + "/" + entry.amount().asset(),
        entry.debitMinusCredit().value(), BigDecimal::add));
    }

    // when
    Map<Asset, BigDecimal> heldMinusOwed = new EnumMap<>(Asset.class);
    for (var account : Account.values()) {
      for (var asset : Asset.values()) {
        var balance = AccountBalance.of(account, asset,
          debitMinusCredit.getOrDefault(account + "/" + asset, BigDecimal.ZERO));
        var signed = account.normalSide() == Side.DEBIT
          ? balance.balance().value()
          : balance.balance().value()
            .negate();
        heldMinusOwed.merge(asset, signed, BigDecimal::add);
      }
    }

    // then
    assertThat(heldMinusOwed.values()).allSatisfy(total -> assertThat(total).isEqualByComparingTo("0"));
  }

  // Random entries, which seldom balance, and balanced ones, so that both outcomes are tried.
  @Provide
  Arbitrary<List<RequestedEntry>> anyEntries() {
    return Arbitraries.oneOf(entries(), balancedEntries());
  }

  @Provide
  Arbitrary<List<RequestedEntry>> entries() {
    var entry = Combinators.combine(accounts(), Arbitraries.of(Side.values()), Arbitraries.of(Asset.values()),
      Arbitraries.integers().between(1, 1_000_000)).as(
        (account, side, asset, units) -> new RequestedEntry(account,
          side, asset, unitsOf(asset, units)));
    return entry.list().ofMinSize(2).ofMaxSize(8);
  }

  // A movement of one or more Assets, each split into debits and credits that sum to the same amount.
  @Provide
  Arbitrary<List<RequestedEntry>> balancedEntries() {
    var movement = Combinators.combine(Arbitraries.of(Asset.values()), Arbitraries.integers().between(1, 1_000_000),
      accounts().list().ofMinSize(1).ofMaxSize(3), accounts().list().ofMinSize(1).ofMaxSize(3))
      .as(LedgerProperties::split);
    return movement.list().ofMinSize(1).ofMaxSize(3)
      .map(movements -> movements.stream().flatMap(List::stream).toList())
      .flatMap(entries -> Arbitraries.shuffle(entries));
  }

  @Provide
  Arbitrary<Integer> smallestUnits() {
    return Arbitraries.integers().between(1, 1000);
  }

  @Provide
  Arbitrary<Integer> indexSeed() {
    return Arbitraries.integers().between(0, 100);
  }

  private static Arbitrary<Account> accounts() {
    return Arbitraries.of(Account.values());
  }

  // Debits the debit accounts and credits the credit accounts, each side summing to the movement's amount.
  private static List<RequestedEntry> split(Asset asset, int units, List<Account> debited, List<Account> credited) {
    var entries = new ArrayList<RequestedEntry>();
    entries.addAll(spread(asset, units * debited.size() * credited.size(), debited, Side.DEBIT));
    entries.addAll(spread(asset, units * debited.size() * credited.size(), credited, Side.CREDIT));
    return entries;
  }

  // Spreads a whole number of the Asset's smallest units over the accounts in unequal, positive parts.
  private static List<RequestedEntry> spread(Asset asset, long total, List<Account> accounts, Side side) {
    var entries = new ArrayList<RequestedEntry>();
    var left = total;
    for (var i = 0; i < accounts.size(); i++) {
      var part = i == accounts.size() - 1 ? left : Math.max(1, left / (i + 2));
      left -= part;
      entries.add(new RequestedEntry(accounts.get(i), side, asset, unitsOf(asset, part)));
    }
    return entries;
  }

  private static BigDecimal unitsOf(Asset asset, long units) {
    return BigDecimal.valueOf(units).movePointLeft(asset.decimals());
  }

  private static boolean balancesPerAsset(List<RequestedEntry> entries) {
    Map<Asset, BigDecimal> net = new EnumMap<>(Asset.class);
    entries.forEach(entry -> net.merge(entry.asset(),
      entry.side() == Side.DEBIT ? entry.amount() : entry.amount().negate(), BigDecimal::add));
    return net.values().stream().allMatch(value -> value.signum() == 0);
  }

  private static PostingRequest requestOf(List<RequestedEntry> entries) {
    return new PostingRequest(UUID.randomUUID(), null, "property:" + UUID.randomUUID(), "Random movement", entries);
  }
}
