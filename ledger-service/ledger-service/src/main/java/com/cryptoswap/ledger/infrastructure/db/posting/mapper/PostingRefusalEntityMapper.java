package com.cryptoswap.ledger.infrastructure.db.posting.mapper;

import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.infrastructure.db.posting.PostingRefusalEntity;
import org.mapstruct.Mapper;

@Mapper
public interface PostingRefusalEntityMapper {

  PostingRefusalEntity toEntity(PostingRefusal refusal);

  PostingRefusal toDomain(PostingRefusalEntity entity);
}
