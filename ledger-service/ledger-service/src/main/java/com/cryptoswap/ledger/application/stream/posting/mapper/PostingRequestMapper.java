package com.cryptoswap.ledger.application.stream.posting.mapper;

import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import org.mapstruct.Mapper;

@Mapper
public interface PostingRequestMapper {

  PostingRequest toDomain(PostingRequestedEvent event);
}
