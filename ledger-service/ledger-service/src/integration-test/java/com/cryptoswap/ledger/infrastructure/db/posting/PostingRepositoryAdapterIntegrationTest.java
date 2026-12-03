package com.cryptoswap.ledger.infrastructure.db.posting;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.credit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.debit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.unassignedPostingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import com.cryptoswap.ledger.domain.posting.PostingRefusalRepository;
import com.cryptoswap.ledger.domain.posting.PostingRepository;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.domain.posting.model.core.RefusalReason;
import com.cryptoswap.ledger.test.FullContextIntegrationTest;
import com.cryptoswap.ledger.test.fixtures.PostingFixtures;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class PostingRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final Instant POSTED_AT = Instant.parse("2026-12-01T10:15:30.123456Z");

  private final PostingRepository postings;
  private final PostingRefusalRepository refusals;
  private final TransactionTemplate transaction;

  @Autowired
  PostingRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, PostingRepository postings,
    PostingRefusalRepository refusals, TransactionTemplate transaction) {
    super(objectMapper);
    this.postings = postings;
    this.refusals = refusals;
    this.transaction = transaction;
  }

  @Test
  void shouldReadBackAPostingWithItsEntriesInTheAssetsDecimals() {
    // given
    var posting = Posting.createNew(requestFor(UUID.randomUUID(), "eth").entries(List.of(
      debit(Account.VENUE, Asset.ETH, "10.000000000000000001"),
      credit(Account.OWED_TO_GUESTS, Asset.ETH, "10.000000000000000001"))).build(), POSTED_AT);

    // when
    inTransaction(() -> postings.save(posting));
    var actual = inTransaction(() -> postings.findByReference(posting.reference())).orElseThrow();

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("entries").isEqualTo(posting);
    assertThat(actual.entries()).extracting(entry -> entry.amount().value().toPlainString())
      .containsExactly("10.000000000000000001", "10.000000000000000001");
    assertThat(actual.entries()).extracting(entry -> entry.account())
      .containsExactly(Account.VENUE, Account.OWED_TO_GUESTS);
  }

  @Test
  void shouldReadBackAPostingWithADepositAddressAndNoExchange() {
    // given
    var posting = Posting.createNew(unassignedPostingRequestBuilder().reference("unassigned:" + UUID.randomUUID())
      .build(), POSTED_AT);

    // when
    inTransaction(() -> postings.save(posting));
    var actual = inTransaction(() -> postings.findByReference(posting.reference())).orElseThrow();

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("entries").isEqualTo(posting);
  }

  @Test
  void shouldReadBackARefusalWithADepositAddressAndNoExchange() {
    // given
    var request = unassignedPostingRequestBuilder().reference("unassigned-refused:" + UUID.randomUUID()).build();
    var refusal = PostingRefusal.createNew(request, RefusalReason.UNBALANCED, POSTED_AT);

    // when
    inTransaction(() -> refusals.save(refusal));
    var actual = inTransaction(() -> refusals.findByReference(request.reference())).orElseThrow();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(refusal);
  }

  @Test
  void shouldRefuseASecondPostingWithTheSameReference() {
    // given
    var exchangeId = UUID.randomUUID();
    var first = Posting.createNew(requestFor(exchangeId, "same").build(), POSTED_AT);
    var second = Posting.createNew(requestFor(exchangeId, "same").build(), POSTED_AT);
    inTransaction(() -> postings.save(first));

    // when / then
    assertThatThrownBy(() -> inTransaction(() -> postings.save(second)))
      .isInstanceOf(DuplicateReferenceException.class)
      .hasMessage("A request with reference %s was recorded concurrently".formatted(second.reference()));
  }

  @Test
  void shouldPageThePostingsOfOneExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var saved = List.of(
      Posting.createNew(requestFor(exchangeId, "third").build(), POSTED_AT.plus(2, ChronoUnit.SECONDS)),
      Posting.createNew(requestFor(exchangeId, "first").build(), POSTED_AT),
      Posting.createNew(requestFor(exchangeId, "second").build(), POSTED_AT.plus(1, ChronoUnit.SECONDS)),
      Posting.createNew(requestFor(UUID.randomUUID(), "other").build(), POSTED_AT));
    saved.forEach(posting -> inTransaction(() -> postings.save(posting)));

    // when
    var firstPage = inTransaction(() -> postings.findByExchangeId(exchangeId, 0, 2));
    var secondPage = inTransaction(() -> postings.findByExchangeId(exchangeId, 1, 2));

    // then
    assertThat(firstPage.items()).extracting(Posting::reference)
      .containsExactly(exchangeId + ":first", exchangeId + ":second");
    assertThat(secondPage.items()).extracting(Posting::reference).containsExactly(exchangeId + ":third");
    assertThat(List.of(firstPage.page(), firstPage.size(), (int) firstPage.totalItems(), secondPage.page()))
      .containsExactly(0, 2, 3, 1);
  }

  @Test
  void shouldSumDebitsMinusCreditsPerAccountAndAsset() {
    // given
    var before = netBalances();
    var exchangeId = UUID.randomUUID();
    inTransaction(() -> postings.save(Posting.createNew(requestFor(exchangeId, "deposit").build(), POSTED_AT)));
    inTransaction(() -> postings.save(Posting.createNew(requestFor(exchangeId, "sweep").entries(List.of(
      debit(Account.VENUE, Asset.BTC, "0.3"), credit(Account.CUSTODY, Asset.BTC, "0.3"))).build(), POSTED_AT)));

    // when
    var after = netBalances();

    // then
    assertThat(change(before, after, "CUSTODY/BTC")).isEqualByComparingTo("0.2");
    assertThat(change(before, after, "VENUE/BTC")).isEqualByComparingTo("0.3");
    assertThat(change(before, after, "OWED_TO_GUESTS/BTC")).isEqualByComparingTo("-0.5");
  }

  @Test
  void shouldReadBackARefusalAndRefuseItsReferenceTwice() {
    // given
    var request = requestFor(UUID.randomUUID(), "refused").build();
    var refusal = PostingRefusal.createNew(request, RefusalReason.UNBALANCED, POSTED_AT);
    var again = PostingRefusal.createNew(request, RefusalReason.UNBALANCED, POSTED_AT);

    // when
    inTransaction(() -> refusals.save(refusal));
    var actual = inTransaction(() -> refusals.findByReference(request.reference()));

    // then
    assertThat(actual).contains(refusal);
    assertThatThrownBy(() -> inTransaction(() -> refusals.save(again)))
      .isInstanceOf(DuplicateReferenceException.class);
  }

  @Test
  void shouldRefuseToRecordAReferenceAsBothPostedAndRefused() {
    // given
    var request = requestFor(UUID.randomUUID(), "both").build();
    inTransaction(() -> postings.save(Posting.createNew(request, POSTED_AT)));
    var refusal = PostingRefusal.createNew(request, RefusalReason.UNBALANCED, POSTED_AT);

    // when / then
    assertThatThrownBy(() -> inTransaction(() -> refusals.save(refusal)))
      .isInstanceOf(DuplicateReferenceException.class);
    assertThat(inTransaction(() -> refusals.findByReference(request.reference()))).isEmpty();
  }

  @Test
  void shouldFindNoPostingOrRefusalForAnUnknownReference() {
    // when
    var actual = List.of(inTransaction(() -> postings.findByReference("unknown")).isPresent(),
      inTransaction(() -> refusals.findByReference("unknown")).isPresent());

    // then
    assertThat(actual).containsExactly(false, false);
  }

  private static PostingFixtures.PostingRequestBuilder requestFor(UUID exchangeId, String name) {
    return postingRequestBuilder().exchangeId(exchangeId).reference(exchangeId + ":" + name);
  }

  private Map<String, BigDecimal> netBalances() {
    return inTransaction(() -> postings.findNetBalances()).stream()
      .collect(Collectors.toMap(balance -> balance.account() + "/" + balance.asset(),
        balance -> balance.debitMinusCredit().value()));
  }

  private static BigDecimal change(Map<String, BigDecimal> before, Map<String, BigDecimal> after, String key) {
    return after.getOrDefault(key, BigDecimal.ZERO).subtract(before.getOrDefault(key, BigDecimal.ZERO));
  }

  private <T> T inTransaction(java.util.function.Supplier<T> work) {
    return transaction.execute(status -> work.get());
  }
}
