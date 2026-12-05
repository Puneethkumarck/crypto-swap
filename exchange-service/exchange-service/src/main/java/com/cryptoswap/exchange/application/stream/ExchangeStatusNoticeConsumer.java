package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.application.stream.mapper.ExchangeStatusNoticeMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The exchangeStatusNotice binding: exchange-service's own Status topic, read on a consumer group of its own by the
// Notifier (ADR-0007, ADR-0014, #41). A record that cannot be read, that lacks a field or that names no Exchange, and
// a refusal of our own configuration by the email vendor, go to the dead-letter topic without being retried. The
// vendor being unavailable, or a database that cannot be reached for the moment, is retried a bounded number of times.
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
