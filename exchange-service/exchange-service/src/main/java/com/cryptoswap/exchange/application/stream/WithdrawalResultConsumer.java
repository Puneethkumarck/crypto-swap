package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.WithdrawalResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The withdrawalResult binding: venue-service's withdrawal results (ADR-0014), handed to the Exchange's Workflow
// (ADR-0024, #28). A record that cannot be read, or that breaks the contract (no Exchange ID, reference, amount or
// outcome, a completed result without its hash or fee, an amount that is not positive, or a fee that is negative, in
// another Asset than the amount or not below it), goes to the dead-letter topic without being retried. A Workflow not
// started yet, or a Temporal that cannot be reached, is retried a bounded number of times.
@Component(WithdrawalResultConsumer.BINDING)
class WithdrawalResultConsumer extends PayloadValidatingConsumer<WithdrawalSettledEvent> {

  static final String BINDING = "withdrawalResult";

  private final EventHandler<PayoutSettled> handler;
  private final WithdrawalResultMapper mapper;

  WithdrawalResultConsumer(Validator validator, EventHandler<PayoutSettled> handler, WithdrawalResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(WithdrawalSettledEvent result) {
    handler.handle(mapper.toDomain(result));
  }
}
