package com.cryptoswap.ledger.infrastructure.stream;

import com.cryptoswap.ledger.domain.EventPublisher;
import com.cryptoswap.ledger.domain.posting.model.core.PostingResult;
import com.cryptoswap.ledger.infrastructure.stream.mapper.PostingResultEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes each Posting result to the outbox in the caller's transaction, keyed by the Exchange ID, or by the Deposit
// Address of a request with no Exchange ID (ADR-0014).
// Namastack publishes it only after that transaction commits.
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<PostingResult> {

  private final Outbox outbox;
  private final PostingResultEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(PostingResult event) {
    outbox.schedule(mapper.toEvent(event), event.key());
  }
}
