package com.cryptoswap.venue.application.stream;

import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.application.stream.mapper.WithdrawMapper;
import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component("withdraw")
class WithdrawConsumer extends PayloadValidatingConsumer<WithdrawCommand> {

  private final EventHandler<RequestWithdrawal> handler;
  private final WithdrawMapper mapper;

  WithdrawConsumer(Validator validator, EventHandler<RequestWithdrawal> handler, WithdrawMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(WithdrawCommand command) {
    handler.handle(mapper.toDomain(command));
  }
}
