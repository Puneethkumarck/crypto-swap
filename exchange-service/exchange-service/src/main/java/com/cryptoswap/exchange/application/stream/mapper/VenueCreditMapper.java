package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(imports = Objects.class)
public interface VenueCreditMapper {

  @Mapping(target = "exchangeId", expression = "java(Objects.requireNonNull(report.exchangeId(), \"A credit report has no Exchange ID\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(report.idempotencyReference(), \"A credit report has no reference\"))")
  VenueCredited toDomain(DepositCreditedEvent report);
}
