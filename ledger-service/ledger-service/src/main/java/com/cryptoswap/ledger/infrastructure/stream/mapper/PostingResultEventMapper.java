package com.cryptoswap.ledger.infrastructure.stream.mapper;

import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.domain.posting.model.core.PostingResult;
import org.mapstruct.Mapper;

@Mapper
public interface PostingResultEventMapper {

  PostingProcessedEvent toEvent(PostingResult result);
}
