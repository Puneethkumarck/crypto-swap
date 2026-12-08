package com.cryptoswap.venue.application.stream;

import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.application.stream.mapper.WatchDepositMapper;
import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component("watchDeposit")
class WatchDepositConsumer extends PayloadValidatingConsumer<WatchDepositCommand> {

  private final EventHandler<WatchDeposit> handler;
  private final WatchDepositMapper mapper;

  WatchDepositConsumer(Validator validator, EventHandler<WatchDeposit> handler, WatchDepositMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(WatchDepositCommand command) {
    handler.handle(mapper.toDomain(command));
  }
}
