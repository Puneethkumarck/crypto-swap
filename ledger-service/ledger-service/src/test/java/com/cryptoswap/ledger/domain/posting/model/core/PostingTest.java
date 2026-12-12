package com.cryptoswap.ledger.domain.posting.model.core;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_REFERENCE;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_TIME;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.credit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.debit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.unassignedPostingRequestBuilder;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.writeOffPostingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PostingTest {

  @Test
  void shouldAcceptADepositThatBalances() {
    // given
    var request = postingRequestBuilder().build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAWriteOffThatDebitsLossesAndCreditsCustody() {
    // given
    var request = writeOffPostingRequestBuilder().build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAPostingThatBalancesInEachOfTwoAssets() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.VENUE, Asset.ETH, "10"),
      credit(Account.VENUE, Asset.BTC, "0.5"),
      credit(Account.OWED_TO_GUESTS, Asset.ETH, "10"),
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptTheReturnOfABtcDepositWithItsWithheldAndPaidFee() {
    // given
    var request = unassignedPostingRequestBuilder().entries(List.of(
      debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
      credit(Account.CUSTODY, Asset.BTC, "0.00995"),
      credit(Account.NETWORK_FEES, Asset.BTC, "0.00005"),
      debit(Account.NETWORK_FEES, Asset.BTC, "0.00004"),
      credit(Account.CUSTODY, Asset.BTC, "0.00004"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptTheReturnOfATokenDepositWithItsFeeInEth() {
    // given
    var request = unassignedPostingRequestBuilder().entries(List.of(
      debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.USDT, "25"),
      credit(Account.CUSTODY, Asset.USDT, "25"),
      debit(Account.NETWORK_FEES, Asset.ETH, "0.0004"),
      credit(Account.CUSTODY, Asset.ETH, "0.0004"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAmountsWrittenWithDifferentScales() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.50000000"),
      credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"),
      credit(Account.MARGIN, Asset.BTC, "0.1"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldRefuseAPostingWhoseDebitsExceedItsCredits() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"),
      credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).contains(RefusalReason.UNBALANCED);
  }

  @Test
  void shouldRefuseAPostingThatBalancesInTotalButNotPerAsset() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.USDT, "1"),
      credit(Account.OWED_TO_GUESTS, Asset.USDC, "1"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).contains(RefusalReason.UNBALANCED);
  }

  @Test
  void shouldRefuseAPostingWithOnlyDebits() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"),
      debit(Account.NETWORK_FEES, Asset.BTC, "0.5"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).contains(RefusalReason.UNBALANCED);
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalPlacesThanItsAsset() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.000000001"),
      credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.000000001"))).build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).contains(RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS);
  }

  @Test
  void shouldCreateAPostingFromAnAcceptedRequest() {
    // given
    var request = postingRequestBuilder().build();
    var expected = Posting.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .description("Deposit received")
      .fingerprint(request.fingerprint())
      .postedAt(SOME_TIME)
      .entries(List.of(
        new Entry(Account.CUSTODY, Side.DEBIT, new CryptoAmount(new BigDecimal("0.5"), Asset.BTC)),
        new Entry(Account.OWED_TO_GUESTS, Side.CREDIT, new CryptoAmount(new BigDecimal("0.5"), Asset.BTC))));

    // when
    var actual = Posting.createNew(request, SOME_TIME);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId")
      .isEqualTo(expected.id(actual.id()).publicId(actual.publicId()).build());
    assertThat(actual.id()).isNotEqualTo(actual.publicId());
  }

  @Test
  void shouldRefuseToCreateAPostingFromARefusedRequest() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"),
      credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();

    // when / then
    assertThatThrownBy(() -> Posting.createNew(request, SOME_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The Ledger refuses this request: UNBALANCED");
  }

  @Test
  void shouldNeverHoldAnUnbalancedPosting() {
    // given
    var posting = Posting.createNew(postingRequestBuilder().build(), SOME_TIME).toBuilder();
    var unbalanced = List.of(
      new Entry(Account.CUSTODY, Side.DEBIT, new CryptoAmount(new BigDecimal("0.5"), Asset.BTC)),
      new Entry(Account.OWED_TO_GUESTS, Side.CREDIT, new CryptoAmount(new BigDecimal("0.4"), Asset.BTC)));

    // when / then
    assertThatThrownBy(() -> posting.entries(unbalanced).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Posting's debits must equal its credits in every Asset");
  }

  @Test
  void shouldNeverHoldAPostingWithFewerThanTwoEntries() {
    // given
    var posting = Posting.createNew(postingRequestBuilder().build(), SOME_TIME).toBuilder();

    // when / then
    assertThatThrownBy(() -> posting.entries(List.of()).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Posting has at least two entries, got 0");
  }

  @Test
  void shouldKeepItsEntriesFromChanging() {
    // given
    var posting = Posting.createNew(postingRequestBuilder().build(), SOME_TIME);

    // when / then
    assertThatThrownBy(() -> posting.entries().clear()).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void shouldReportNoRefusalWhenEveryAmountFits() {
    // given
    var request = postingRequestBuilder().build();

    // when
    var actual = Posting.refusalReasonOf(request);

    // then
    assertThat(actual).isEqualTo(Optional.empty());
  }
}
