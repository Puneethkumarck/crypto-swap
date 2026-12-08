package com.cryptoswap.exchange.infrastructure.db.reissue.mapper;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.infrastructure.db.reissue.ActionLinkReissueEntity;
import com.cryptoswap.exchange.infrastructure.db.reissue.ActionLinkReissueKey;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(builder = @Builder(disableBuilder = true), imports = ActionLinkReissueKey.class)
public interface ActionLinkReissueEntityMapper {

  @Mapping(target = "key", expression = "java(new ActionLinkReissueKey(reissue.exchangeId(), "
    + "reissue.idempotencyKey()))")
  ActionLinkReissueEntity toEntity(ActionLinkReissue reissue);

  @Mapping(target = "exchangeId", source = "key.exchangeId")
  @Mapping(target = "idempotencyKey", source = "key.idempotencyKey")
  ActionLinkReissue toDomain(ActionLinkReissueEntity entity);
}
