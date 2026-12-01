package com.cryptoswap.compliance.domain.review;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// Each record commits in its own transaction: a second record under a committed Exchange and key is refused by the
// database's unique key, which is what ReviewService's race handling relies on.
class ReviewCommandHandlerIntegrationTest extends FullContextIntegrationTest {

  private record Refused(boolean duplicate, int entriesOnRecord) {
  }

  private final ReviewCommandHandler commandHandler;
  private final ReviewRecordRepository repository;

  @Autowired
  ReviewCommandHandlerIntegrationTest(ObjectMapper objectMapper, ReviewCommandHandler commandHandler,
    ReviewRecordRepository repository) {
    super(objectMapper);
    this.commandHandler = commandHandler;
    this.repository = repository;
  }

  @Test
  void shouldRefuseASecondDecisionUnderACommittedKey() {
    // given
    var exchangeId = UUID.randomUUID();
    commandHandler.recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, SOME_OPERATOR);

    // when
    var thrown = catchThrowable(() -> commandHandler.recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY,
      ReviewOutcome.RELEASE, SOME_OPERATOR));

    // then
    assertThat(new Refused(thrown instanceof DuplicateIdempotencyKeyException,
      repository.findDecisionsByExchangeId(exchangeId).size())).isEqualTo(new Refused(true, 1));
  }

  @Test
  void shouldRefuseASecondLinkUnderACommittedKey() {
    // given
    var exchangeId = UUID.randomUUID();
    commandHandler.linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE, SOME_OPERATOR);

    // when
    var thrown = catchThrowable(() -> commandHandler.linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY,
      SOME_DOCUMENT_REFERENCE, SOME_OPERATOR));

    // then
    assertThat(new Refused(thrown instanceof DuplicateIdempotencyKeyException,
      repository.findKycDocumentsByExchangeId(exchangeId).size())).isEqualTo(new Refused(true, 1));
  }
}
