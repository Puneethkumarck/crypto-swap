package com.cryptoswap.exchange.infrastructure.stream.mapper;

import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The Exchange's domain events as the contracts exchange-service-api publishes; a Status maps by its name.
@Mapper
public interface ExchangeEventMapper {

  @Mapping(target = "exchangeId", source = "publicId")
  ExchangeStatusChangedEvent toContract(ExchangeStatusChanged event);
}
