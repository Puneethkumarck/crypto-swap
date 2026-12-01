package com.cryptoswap.ledger.infrastructure.db.posting.mapper;

import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import com.cryptoswap.ledger.domain.posting.model.core.Entry;
import com.cryptoswap.ledger.domain.posting.model.core.NetBalance;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.infrastructure.db.posting.AccountBalanceViewEntity;
import com.cryptoswap.ledger.infrastructure.db.posting.PostingEntity;
import com.cryptoswap.ledger.infrastructure.db.posting.PostingEntryEntity;
import java.util.Objects;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper
public interface PostingEntityMapper {

  PostingEntity toEntity(Posting posting);

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "line", ignore = true)
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  PostingEntryEntity toEntity(Entry entry);

  @AfterMapping
  default void numberEntries(@MappingTarget PostingEntity entity) {
    var entries = entity.getEntries();
    for (var line = 0; line < entries.size(); line++) {
      entries.get(line).setLine(line);
    }
  }

  Posting toDomain(PostingEntity entity);

  // The database keeps 18 decimal places for every Asset; the domain writes each amount with its Asset's decimals.
  default Entry toDomain(PostingEntryEntity entity) {
    var amount = new CryptoAmount(Objects.requireNonNull(entity.getAmount()),
      Objects.requireNonNull(entity.getAsset()));
    return new Entry(Objects.requireNonNull(entity.getAccount()), Objects.requireNonNull(entity.getSide()),
      amount.toAssetScale());
  }

  default NetBalance toDomain(AccountBalanceViewEntity entity) {
    var key = Objects.requireNonNull(entity.getKey());
    return new NetBalance(Objects.requireNonNull(key.getAccount()),
      new CryptoAmount(Objects.requireNonNull(entity.getDebitMinusCredit()), Objects.requireNonNull(key.getAsset())));
  }
}
