package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.exchange.application.stream.mapper.DepositScreeningResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreened;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The depositScreeningResult binding: compliance-service's deposit screening decisions (ADR-0014), handed to the
// Exchange's Workflow (ADR-0024). A record that cannot be read, or that lacks its Exchange ID, reference or decision,
// goes to the dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be
// reached, is retried a bounded number of times.
@Component(DepositScreeningResultConsumer.BINDING)
class DepositScreeningResultConsumer extends PayloadValidatingConsumer<DepositScreeningDecision> {

  static final String BINDING = "depositScreeningResult";

  private final EventHandler<DepositScreened> handler;
  private final DepositScreeningResultMapper mapper;

  DepositScreeningResultConsumer(Validator validator, EventHandler<DepositScreened> handler,
    DepositScreeningResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(DepositScreeningDecision result) {
    handler.handle(mapper.toDomain(result));
  }
}
