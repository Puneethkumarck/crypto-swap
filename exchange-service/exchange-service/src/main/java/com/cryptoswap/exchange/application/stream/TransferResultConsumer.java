package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.stream.mapper.TransferResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import lombok.extern.slf4j.Slf4j;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The transferResult binding: custody-service's transfer results (ADR-0014), handed to the Exchange's Workflow
// (ADR-0024). The topic also carries the result of a returned deposit no Exchange holds, which has no Exchange ID and
// is logged and dropped. A record that cannot be read, or that breaks the contract (no reference or outcome, a
// completed result without a hash, a fee without its Asset), goes to the dead-letter topic without being retried. A
// Workflow not started yet, or a Temporal that cannot be reached, is retried a bounded number of times.
@Slf4j
@Component(TransferResultConsumer.BINDING)
class TransferResultConsumer extends PayloadValidatingConsumer<TransferSettledEvent> {

  static final String BINDING = "transferResult";

  private final EventHandler<TransferSettled> handler;
  private final TransferResultMapper mapper;

  TransferResultConsumer(Validator validator, EventHandler<TransferSettled> handler, TransferResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(TransferSettledEvent result) {
    if (result.exchangeId() == null) {
      log.info("Transfer result of no Exchange skipped transferId={} purpose={} outcome={}", result.transferId(),
        result.purpose(), result.outcome());
      return;
    }
    handler.handle(mapper.toDomain(result));
  }
}
