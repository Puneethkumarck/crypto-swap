package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.PostingResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The postingResult binding: ledger-service's results for Posting requests (ADR-0014), handed to the Exchange's
// Workflow (ADR-0024), or, with no Exchange ID, to the unassigned deposit its Deposit Address and reference name
// (#44). A record that cannot be read, or that lacks both IDs, its reference or outcome, goes to the
// dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be reached, is
// retried a bounded number of times.
@Component(PostingResultConsumer.BINDING)
class PostingResultConsumer extends PayloadValidatingConsumer<PostingProcessedEvent> {

  static final String BINDING = "postingResult";

  private final EventHandler<DepositPosted> handler;
  private final EventHandler<UnassignedDepositPosted> unassignedHandler;
  private final PostingResultMapper mapper;

  PostingResultConsumer(Validator validator, EventHandler<DepositPosted> handler,
    EventHandler<UnassignedDepositPosted> unassignedHandler, PostingResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.unassignedHandler = unassignedHandler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(PostingProcessedEvent result) {
    if (result.exchangeId() == null) {
      unassignedHandler.handle(mapper.toUnassigned(result));
      return;
    }
    handler.handle(mapper.toDomain(result));
  }
}
