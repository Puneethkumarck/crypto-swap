package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPosted;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(imports = Objects.class)
public interface PostingResultMapper {

  PostingOutcome toDomain(com.cryptoswap.ledger.api.model.PostingOutcome outcome);

  @Mapping(target = "exchangeId", expression = "java(Objects.requireNonNull(result.exchangeId(), \"A Posting result has no Exchange ID\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(result.reference(), \"A Posting result has no reference\"))")
  @Mapping(target = "outcome", expression = "java(toDomain("
    + "Objects.requireNonNull(result.outcome(), \"A Posting result has no outcome\")))")
  DepositPosted toDomain(PostingProcessedEvent result);

  @Mapping(target = "depositAddress", expression = "java(Objects.requireNonNull(result.depositAddress(), \"A Posting result has neither an Exchange ID nor a Deposit Address\"))")
  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(result.reference(), \"A Posting result has no reference\"))")
  @Mapping(target = "outcome", expression = "java(toDomain("
    + "Objects.requireNonNull(result.outcome(), \"A Posting result has no outcome\")))")
  UnassignedDepositPosted toUnassigned(PostingProcessedEvent result);

  @Mapping(target = "reference", expression = "java(Objects.requireNonNull(result.reference(), \"A Posting result has no reference\"))")
  @Mapping(target = "outcome", expression = "java(toDomain("
    + "Objects.requireNonNull(result.outcome(), \"A Posting result has no outcome\")))")
  WriteOffPosted toWriteOff(PostingProcessedEvent result);
}
