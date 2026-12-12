package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreened;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(imports = Objects.class)
public interface AddressScreeningResultMapper {

  ScreeningDecision toDomain(Decision decision);

  @Mapping(target = "exchangeId", expression = "java(Objects.requireNonNull(result.exchangeId(), \"An address screening decision has no Exchange ID\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(result.reference(), \"An address screening decision has no reference\"))")
  @Mapping(target = "decision", expression = "java(toDomain("
    + "Objects.requireNonNull(result.decision(), \"An address screening decision has no decision\")))")
  AddressScreened toDomain(AddressScreeningDecision result);
}
