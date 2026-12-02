package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreened;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// compliance-service's deposit screening decision as the domain takes it, the decision by its name. Its contract
// marks no field as required, so a missing one fails here or in DepositScreened, and the record is dead-lettered at
// once.
@Mapper(imports = Objects.class)
public interface DepositScreeningResultMapper {

  ScreeningDecision toDomain(Decision decision);

  @Mapping(target = "exchangeId", expression = "java(Objects.requireNonNull(result.exchangeId(), \"A screening decision has no Exchange ID\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(result.reference(), \"A screening decision has no reference\"))")
  @Mapping(target = "decision", expression = "java(toDomain("
    + "Objects.requireNonNull(result.decision(), \"A screening decision has no decision\")))")
  DepositScreened toDomain(DepositScreeningDecision result);
}
