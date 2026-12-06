package com.cryptoswap.exchange.infrastructure.db.reissue.mapper;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.infrastructure.db.reissue.ActionLinkReissueEntity;
import com.cryptoswap.exchange.infrastructure.db.reissue.ActionLinkReissueKey;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// A reissue and its row (#43): the Exchange's internal id and the Idempotency-Key are the row's key. The record has
// no builder; MapStruct uses its canonical constructor.
@Mapper(builder = @Builder(disableBuilder = true), imports = ActionLinkReissueKey.class)
public interface ActionLinkReissueEntityMapper {

  @Mapping(target = "key", expression = "java(new ActionLinkReissueKey(reissue.exchangeId(), "
    + "reissue.idempotencyKey()))")
  ActionLinkReissueEntity toEntity(ActionLinkReissue reissue);

  @Mapping(target = "exchangeId", source = "key.exchangeId")
  @Mapping(target = "idempotencyKey", source = "key.idempotencyKey")
  ActionLinkReissue toDomain(ActionLinkReissueEntity entity);
}
