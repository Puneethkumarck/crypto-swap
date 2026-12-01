package com.cryptoswap.custody.application.stream;

import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.application.stream.mapper.DepositAddressCommandMapper;
import com.cryptoswap.custody.domain.EventHandler;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The releaseDepositAddress binding: ReleaseDepositAddressCommand from exchange-service (ADR-0014).
@Component("releaseDepositAddress")
class ReleaseDepositAddressConsumer extends PayloadValidatingConsumer<ReleaseDepositAddressCommand> {

  private final EventHandler<ReleaseDepositAddress> handler;
  private final DepositAddressCommandMapper mapper;

  ReleaseDepositAddressConsumer(Validator validator, EventHandler<ReleaseDepositAddress> handler,
    DepositAddressCommandMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(ReleaseDepositAddressCommand command) {
    handler.handle(mapper.toDomain(command));
  }
}
