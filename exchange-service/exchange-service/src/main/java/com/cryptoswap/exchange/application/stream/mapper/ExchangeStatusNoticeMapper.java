package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import java.util.Objects;
import org.mapstruct.Mapper;

// A Status change read back from exchange-service's own Status topic for the Notifier (#41). A record with no
// Exchange ID, Status or time fails here, and is dead-lettered at once.
@Mapper
public interface ExchangeStatusNoticeMapper {

  Exchange.Status toDomain(ExchangeStatus status);

  default ExchangeStatusChanged toDomain(ExchangeStatusChangedEvent event) {
    return new ExchangeStatusChanged(
      Objects.requireNonNull(event.exchangeId(), "A Status change has no Exchange ID"),
      toDomain(Objects.requireNonNull(event.status(), "A Status change has no Status")),
      Objects.requireNonNull(event.changedAt(), "A Status change has no time"));
  }
}
