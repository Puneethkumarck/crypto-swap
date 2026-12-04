package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.stream.mapper.TransferResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import lombok.extern.slf4j.Slf4j;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The transferResult binding: custody-service's results for transfer requests (ADR-0014). A result with an Exchange
// ID is handed to the Exchange's Workflow (ADR-0024); the result of a deposit return with no Exchange goes to the
// unassigned deposit its reference names (#44); any other result is not this service's and is skipped. A record that
// cannot be read, or that breaks the contract (no reference or outcome, a completed result without a hash, a fee
// without its Asset), goes to the dead-letter topic without being retried. A Workflow not started yet, a Temporal
// that cannot be reached, or a change that loses a race is retried a bounded number of times.
@Slf4j
@Component(TransferResultConsumer.BINDING)
class TransferResultConsumer extends PayloadValidatingConsumer<TransferSettledEvent> {

  static final String BINDING = "transferResult";

  private final EventHandler<TransferSettled> exchangeHandler;
  private final EventHandler<UnassignedDepositReturnSettled> unassignedDepositHandler;
  private final TransferResultMapper mapper;

  TransferResultConsumer(Validator validator, EventHandler<TransferSettled> exchangeHandler,
    EventHandler<UnassignedDepositReturnSettled> unassignedDepositHandler, TransferResultMapper mapper) {
    super(validator);
    this.exchangeHandler = exchangeHandler;
    this.unassignedDepositHandler = unassignedDepositHandler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(TransferSettledEvent result) {
    if (result.exchangeId() != null) {
      exchangeHandler.handle(mapper.toTransferSettled(result));
      return;
    }
    if (result.purpose() == TransferPurpose.RETURN_DEPOSIT) {
      unassignedDepositHandler.handle(mapper.toUnassignedDepositReturnSettled(result));
      return;
    }
    log.info("Transfer result skipped transferId={} purpose={} outcome={}", result.transferId(), result.purpose(),
      result.outcome());
  }
}
