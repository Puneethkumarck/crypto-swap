package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// venue-service's report that the Venue credited a watched deposit, as the domain takes it: the Exchange and the
// reference; the credited amount stays with venue-service. Its contract marks no field as required, so a missing
// one fails here, and the record is dead-lettered at once.
@Mapper(imports = Objects.class)
public interface VenueCreditMapper {

  @Mapping(target = "exchangeId", expression = "java(Objects.requireNonNull(report.exchangeId(), \"A credit report has no Exchange ID\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(report.idempotencyReference(), \"A credit report has no reference\"))")
  VenueCredited toDomain(DepositCreditedEvent report);
}
