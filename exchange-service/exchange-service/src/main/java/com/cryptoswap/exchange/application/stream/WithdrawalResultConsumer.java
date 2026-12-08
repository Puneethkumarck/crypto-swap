package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.WithdrawalResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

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
