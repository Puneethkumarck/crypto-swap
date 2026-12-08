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
