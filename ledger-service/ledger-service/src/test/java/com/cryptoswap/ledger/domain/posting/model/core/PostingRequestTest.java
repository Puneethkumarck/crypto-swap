package com.cryptoswap.ledger.domain.posting.model.core;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.credit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.debit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.unassignedPostingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.domain.common.model.Asset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PostingRequestTest {

  @Test
  void shouldGiveTheSameRequestTheSameFingerprint() {
    // given
    var first = postingRequestBuilder().build();
    var second = postingRequestBuilder().build();

    // when
    var actual = first.fingerprint();

    // then
    assertThat(actual).isEqualTo(second.fingerprint()).hasSize(64).matches("[0-9a-f]+");
  }

  @Test
  void shouldKeepTheFingerprintOfARequestWithAnExchangeAndNoDepositAddress() {
    // given
    var request = postingRequestBuilder().build();

    // when
    var actual = request.fingerprint();

    // then
    assertThat(actual).isEqualTo("7c23e6c29bf9d845103f9031ef74a3ba3aaac7c98ebf3a23af8f896ce48aa067");
  }

  @Test
  void shouldTellApartRequestsThatDifferOnlyInTheirDepositAddress() {
    // given
    var first = unassignedPostingRequestBuilder().build();
    var second = unassignedPostingRequestBuilder().depositAddress("bc1qanother0address").build();

    // when
    var actual = first.fingerprint();

    // then
    assertThat(actual).isNotEqualTo(second.fingerprint());
  }

  @Test
  void shouldTellAnExchangeFromAnExchangeWithADepositAddress() {
    // given
    var withoutAddress = postingRequestBuilder().build();
    var withAddress = postingRequestBuilder().depositAddress(SOME_DEPOSIT_ADDRESS).build();

    // when
    var actual = withoutAddress.fingerprint();

    // then
    assertThat(actual).isNotEqualTo(withAddress.fingerprint());
  }

  @Test
  void shouldRefuseARequestWithNeitherAnExchangeNorADepositAddress() {
    // when/then
    assertThatThrownBy(() -> unassignedPostingRequestBuilder().depositAddress(null).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Posting request names an Exchange or a Deposit Address");
  }

  @Test
  void shouldCountAmountsByValueNotByScale() {
    // given
    var first = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5"))).build();
    var second = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.50000000"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.500"))).build();

    // when
    var actual = first.fingerprint();

    // then
    assertThat(actual).isEqualTo(second.fingerprint());
  }

  @Test
  void shouldTellApartRequestsThatDifferInAnything() {
    // given
    var base = postingRequestBuilder().build();
    var variants = List.of(
      postingRequestBuilder().exchangeId(UUID.randomUUID()).build(),
      postingRequestBuilder().description("Sweep").build(),
      postingRequestBuilder().entries(List.of(
        debit(Account.VENUE, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5"))).build(),
      postingRequestBuilder().entries(List.of(
        credit(Account.CUSTODY, Asset.BTC, "0.5"), debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5"))).build(),
      postingRequestBuilder().entries(List.of(
        debit(Account.CUSTODY, Asset.ETH, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.ETH, "0.5"))).build(),
      postingRequestBuilder().entries(List.of(
        debit(Account.CUSTODY, Asset.BTC, "0.6"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.6"))).build());

    // when
    var actual = variants.stream().map(PostingRequest::fingerprint).toList();

    // then
    assertThat(actual).doesNotContain(base.fingerprint()).doesNotHaveDuplicates();
  }

  @Test
  void shouldNotLetADescriptionPassForAnEntry() {
    // given
    var entry = debit(Account.CUSTODY, Asset.BTC, "1");
    var rest = List.of(debit(Account.VENUE, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "1.5"));
    var withLongDescription = postingRequestBuilder().description("d\nCUSTODY DEBIT BTC 1").entries(rest).build();
    var withEntry = postingRequestBuilder().description("d").entries(List.of(entry, rest.get(0), rest.get(1)))
      .build();

    // when
    var actual = withLongDescription.fingerprint();

    // then
    assertThat(actual).isNotEqualTo(withEntry.fingerprint());
  }

  @Test
  void shouldLeaveTheReferenceOutOfTheFingerprint() {
    // given
    var first = postingRequestBuilder().reference("a").build();
    var second = postingRequestBuilder().reference("b").build();

    // when
    var actual = first.fingerprint();

    // then
    assertThat(actual).isEqualTo(second.fingerprint());
  }
}
