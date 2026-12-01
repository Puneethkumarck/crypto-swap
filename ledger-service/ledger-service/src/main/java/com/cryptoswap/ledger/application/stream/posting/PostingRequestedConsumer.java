package com.cryptoswap.ledger.application.stream.posting;

import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.application.stream.PayloadValidatingConsumer;
import com.cryptoswap.ledger.application.stream.posting.mapper.PostingRequestMapper;
import com.cryptoswap.ledger.domain.EventHandler;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The postingRequested binding: reads Posting requests from ledger-service's requests topic.
@Component("postingRequested")
public class PostingRequestedConsumer extends PayloadValidatingConsumer<PostingRequestedEvent> {

  private final EventHandler<PostingRequest> handler;
  private final PostingRequestMapper mapper;

  public PostingRequestedConsumer(Validator validator, EventHandler<PostingRequest> handler,
    PostingRequestMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(PostingRequestedEvent payload) {
    handler.handle(mapper.toDomain(payload));
  }
}
