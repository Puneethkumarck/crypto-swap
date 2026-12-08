package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.PostingResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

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
