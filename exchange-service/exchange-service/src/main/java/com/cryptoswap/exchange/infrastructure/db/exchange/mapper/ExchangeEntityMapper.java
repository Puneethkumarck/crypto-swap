package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.infrastructure.db.exchange.CreationRequestEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.StageHistoryEmbeddable;
import com.github.f4b6a3.uuid.UuidCreator;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The Exchange's builder is package-private; MapStruct uses its canonical constructor. Amounts are
// stored as numbers, each with the Asset of its side; the stage column holds the current Stage, and
// reading back, the history alone gives it. A creation request's row id is made here: the domain has
// no use for it.
@Mapper(builder = @Builder(disableBuilder = true), imports = {CryptoAmount.class, Objects.class, Pair.class,
  UuidCreator.class})
public interface ExchangeEntityMapper {

  @Mapping(target = "idempotencyKey", source = "idempotencyKey.value")
  @Mapping(target = "sendAsset", source = "pair.send")
  @Mapping(target = "receiveAsset", source = "pair.receive")
  @Mapping(target = "sendAmount", source = "sendAmount.value")
  @Mapping(target = "receiveAmount", source = "receiveAmount.value")
  @Mapping(target = "actionSecretHash", source = "actionSecretHash.value")
  @Mapping(target = "stage", expression = "java(exchange.getCurrentState())")
  ExchangeEntity toEntity(Exchange exchange);

  @Mapping(target = "pair", expression = "java(new Pair(Objects.requireNonNull(entity.getSendAsset()), "
    + "Objects.requireNonNull(entity.getReceiveAsset())))")
  @Mapping(target = "sendAmount", expression = "java(new CryptoAmount(Objects.requireNonNull(entity.getSendAmount()), "
    + "Objects.requireNonNull(entity.getSendAsset())))")
  @Mapping(target = "receiveAmount", expression = "java(new CryptoAmount("
    + "Objects.requireNonNull(entity.getReceiveAmount()), Objects.requireNonNull(entity.getReceiveAsset())))")
  Exchange toDomain(ExchangeEntity entity);

  @Mapping(target = "id", expression = "java(UuidCreator.getTimeOrderedEpoch())")
  @Mapping(target = "idempotencyKey", source = "idempotencyKey.value")
  CreationRequestEntity toEntity(CreationRequest request);

  CreationRequest toDomain(CreationRequestEntity entity);

  StageHistoryEmbeddable toEmbeddable(StageHistory history);

  StageHistory toStageHistory(StageHistoryEmbeddable row);

  default @Nullable DepositEmbeddable toEmbeddable(@Nullable Deposit deposit) {
    if (deposit == null) {
      return null;
    }
    var row = new DepositEmbeddable();
    row.setTransferId(deposit.transferId());
    row.setTransactionHash(deposit.transactionHash());
    row.setAmount(deposit.amount().value());
    row.setAsset(deposit.amount().asset());
    row.setConfirmations(deposit.confirmations());
    row.setRequiredConfirmations(deposit.requiredConfirmations());
    return row;
  }

  // A row with no transfer ID holds no deposit: either every deposit column is set or none is.
  default @Nullable Deposit toDeposit(@Nullable DepositEmbeddable row) {
    if (row == null || row.getTransferId() == null) {
      return null;
    }
    return new Deposit(row.getTransferId(), Objects.requireNonNull(row.getTransactionHash()),
      new CryptoAmount(Objects.requireNonNull(row.getAmount()), Objects.requireNonNull(row.getAsset())),
      Objects.requireNonNull(row.getConfirmations()), Objects.requireNonNull(row.getRequiredConfirmations()));
  }

  default IdempotencyKey toIdempotencyKey(UUID value) {
    return new IdempotencyKey(value);
  }

  default ActionSecretHash toActionSecretHash(String value) {
    return new ActionSecretHash(value);
  }

  default Instant toInstant(ZonedDateTime changedAt) {
    return changedAt.toInstant();
  }

  default ZonedDateTime toUtc(Instant changedAt) {
    return changedAt.atZone(ZoneOffset.UTC);
  }

  default String toName(UserDetails changedBy) {
    return changedBy.name();
  }

  default UserDetails toUserDetails(String name) {
    return new UserDetails(name);
  }
}
