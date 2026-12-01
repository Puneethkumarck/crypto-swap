package com.cryptoswap.custody.application.stream;

import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.application.stream.mapper.TransferCommandMapper;
import com.cryptoswap.custody.domain.EventHandler;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The requestTransfer binding: RequestTransferCommand from exchange-service (ADR-0014). A request
// whose send the custody vendor has not settled is thrown back and tried again.
@Component("requestTransfer")
class RequestTransferConsumer extends PayloadValidatingConsumer<RequestTransferCommand> {

  private final EventHandler<RequestTransfer> handler;
  private final TransferCommandMapper mapper;

  RequestTransferConsumer(Validator validator, EventHandler<RequestTransfer> handler, TransferCommandMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(RequestTransferCommand command) {
    handler.handle(mapper.toDomain(command));
  }
}
