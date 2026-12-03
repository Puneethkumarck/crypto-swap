package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.stream.mapper.TransferResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import lombok.extern.slf4j.Slf4j;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The transferResult binding: custody-service's results for transfer requests (ADR-0014). The result of a deposit
// return with no Exchange goes to the unassigned deposit its reference names (#44); any other result is not this
// service's yet and is skipped. A record that cannot be read, or that lacks a field the result needs, goes to the
// dead-letter topic without being retried; a change that loses a race is retried a bounded number of times.
@Slf4j
@Component(TransferResultConsumer.BINDING)
class TransferResultConsumer extends PayloadValidatingConsumer<TransferSettledEvent> {

  static final String BINDING = "transferResult";

  private final EventHandler<UnassignedDepositReturnSettled> handler;
  private final TransferResultMapper mapper;

  TransferResultConsumer(Validator validator, EventHandler<UnassignedDepositReturnSettled> handler,
    TransferResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(TransferSettledEvent result) {
    if (result.purpose() != TransferPurpose.RETURN_DEPOSIT || result.exchangeId() != null) {
      log.info("Transfer result skipped transferId={} purpose={}", result.transferId(), result.purpose());
      return;
    }
    handler.handle(mapper.toDomain(result));
  }
}
