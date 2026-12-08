package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.application.stream.mapper.ExchangeStatusNoticeMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component(ExchangeStatusNoticeConsumer.BINDING)
class ExchangeStatusNoticeConsumer extends PayloadValidatingConsumer<ExchangeStatusChangedEvent> {

  static final String BINDING = "exchangeStatusNotice";

  private final EventHandler<ExchangeStatusChanged> handler;
  private final ExchangeStatusNoticeMapper mapper;

  ExchangeStatusNoticeConsumer(Validator validator, EventHandler<ExchangeStatusChanged> handler,
    ExchangeStatusNoticeMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(ExchangeStatusChangedEvent event) {
    handler.handle(mapper.toDomain(event));
  }
}
