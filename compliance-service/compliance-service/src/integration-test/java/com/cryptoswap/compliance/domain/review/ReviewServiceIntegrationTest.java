package com.cryptoswap.compliance.domain.review;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.review.model.core.RecordedEntry;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

// Concurrent requests under one key: the database's unique key settles the race, the loser answers with the
// winner's entry as one on record rather than created, and one entry is on record.
class ReviewServiceIntegrationTest extends FullContextIntegrationTest {

  private record Outcome<T>(T first, T second, long created, int entriesOnRecord) {
  }

  private final ReviewService service;
  private final ReviewRecordRepository repository;

  @Autowired
  ReviewServiceIntegrationTest(ObjectMapper objectMapper, ReviewService service, ReviewRecordRepository repository) {
    super(objectMapper);
    this.service = service;
    this.repository = repository;
  }

  @RepeatedTest(3)
  void shouldRecordOneDecisionForTwoConcurrentRequests() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var answers = bothAtOnce(() -> service.recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE,
      SOME_OPERATOR));

    // then
    var recorded = repository.findDecisionsByExchangeId(exchangeId);
    assertThat(outcomeOf(answers, recorded.size()))
      .isEqualTo(new Outcome<>(recorded.getFirst(), recorded.getFirst(), 1, 1));
  }

  @RepeatedTest(3)
  void shouldRecordOneLinkForTwoConcurrentRequests() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var answers = bothAtOnce(() -> service.linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY,
      SOME_DOCUMENT_REFERENCE, SOME_OPERATOR));

    // then
    var recorded = repository.findKycDocumentsByExchangeId(exchangeId);
    assertThat(outcomeOf(answers, recorded.size()))
      .isEqualTo(new Outcome<>(recorded.getFirst(), recorded.getFirst(), 1, 1));
  }

  private static <T> Outcome<T> outcomeOf(List<RecordedEntry<T>> answers, int entriesOnRecord) {
    return new Outcome<>(answers.get(0).entry(), answers.get(1).entry(),
      answers.stream().filter(RecordedEntry::created).count(), entriesOnRecord);
  }

  private static <T> List<T> bothAtOnce(Callable<T> call) throws Exception {
    var start = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      Callable<T> afterStart = () -> {
        start.await();
        return call.call();
      };
      List<Future<T>> futures = List.of(executor.submit(afterStart), executor.submit(afterStart));
      start.countDown();
      return List.of(futures.get(0).get(30, TimeUnit.SECONDS), futures.get(1).get(30, TimeUnit.SECONDS));
    }
  }
}
