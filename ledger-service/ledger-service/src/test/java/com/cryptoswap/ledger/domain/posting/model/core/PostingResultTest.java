package com.cryptoswap.ledger.domain.posting.model.core;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_REFERENCE;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_TIME;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostingResultTest {

  @Test
  void shouldReportAPostedRequestWithItsPostingsPublicId() {
    // given
    var posting = Posting.createNew(postingRequestBuilder().build(), SOME_TIME);

    // when
    var actual = PostingResult.posted(posting);

    // then
    assertThat(actual).isEqualTo(new PostingResult(SOME_EXCHANGE_ID, null, SOME_REFERENCE, PostingOutcome.POSTED,
      posting.publicId(), null));
  }

  @Test
  void shouldReportARefusedRequestWithItsReason() {
    // given
    var refusal = PostingRefusal.createNew(postingRequestBuilder().build(), RefusalReason.UNBALANCED, SOME_TIME);

    // when
    var actual = PostingResult.refused(refusal);

    // then
    assertThat(actual).isEqualTo(new PostingResult(SOME_EXCHANGE_ID, null, SOME_REFERENCE, PostingOutcome.REFUSED, null,
      RefusalReason.UNBALANCED));
  }

  @Test
  void shouldRecordARefusalWithTheRequestsFingerprint() {
    // given
    var request = postingRequestBuilder().build();

    // when
    var actual = PostingRefusal.createNew(request, RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS, SOME_TIME);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(PostingRefusal.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFERENCE)
      .fingerprint(request.fingerprint())
      .reason(RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS)
      .refusedAt(SOME_TIME)
      .id(actual.id())
      .build());
  }
}
