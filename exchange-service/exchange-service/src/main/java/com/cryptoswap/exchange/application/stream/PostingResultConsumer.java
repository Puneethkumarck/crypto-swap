package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.PostingResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The postingResult binding: ledger-service's results for Posting requests (ADR-0014), handed to the Exchange's
// Workflow (ADR-0024). A record that cannot be read, or that lacks its Exchange ID, reference or outcome, goes to the
// dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be reached, is
// retried a bounded number of times.
@Component(PostingResultConsumer.BINDING)
class PostingResultConsumer extends PayloadValidatingConsumer<PostingProcessedEvent> {

  static final String BINDING = "postingResult";

  private final EventHandler<DepositPosted> handler;
  private final PostingResultMapper mapper;

  PostingResultConsumer(Validator validator, EventHandler<DepositPosted> handler, PostingResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(PostingProcessedEvent result) {
    handler.handle(mapper.toDomain(result));
  }
}
