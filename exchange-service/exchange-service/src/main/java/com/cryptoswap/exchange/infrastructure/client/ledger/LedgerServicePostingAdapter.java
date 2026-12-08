package com.cryptoswap.exchange.infrastructure.client.ledger;

import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.PostingProvider;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import com.cryptoswap.exchange.infrastructure.client.ledger.mapper.LedgerPostingMapper;
import com.cryptoswap.ledger.api.model.ApiError;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.client.LedgerServiceClient;
import com.cryptoswap.ledger.client.LedgerServiceException;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class LedgerServicePostingAdapter implements PostingProvider {

  static final String SERVICE = "ledger-service";
  private static final int CLIENT_ERROR = 400;
  private static final int SERVER_ERROR = 500;

  private final LedgerServiceClient ledgerServiceClient;
  private final LedgerPostingMapper mapper;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public PostingPage postingsOf(ListPostingsQuery query) {
    PostingPageResponse answer;
    try {
      answer = ledgerServiceClient.findPostingsOfExchange(query.exchangeId(), query.page(), query.size());
    } catch (LedgerServiceException e) {
      throw translate(e);
    }
    if (!isComplete(answer)) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "no page, or a Posting without its Exchange", null);
    }
    if (!answer.items().stream().allMatch(posting -> query.exchangeId().equals(posting.exchangeId()))) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "a Posting of another Exchange", null);
    }
    try {
      return mapper.toDomain(answer);
    } catch (NullPointerException | IllegalArgumentException e) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "a Posting missing a field or with a bad amount",
        e);
    }
  }

  private static boolean isComplete(@Nullable PostingPageResponse answer) {
    return answer != null && answer.items() != null
      && answer.items().stream().allMatch(posting -> posting != null && posting.exchangeId() != null);
  }

  private static RuntimeException translate(LedgerServiceException e) {
    if (BrokenOffAnswers.brokenOff(e)) {
      return DependencyUnavailableException.of(SERVICE, 0, e);
    }
    var status = e.httpStatus();
    if (status <= 0 || status >= SERVER_ERROR) {
      return DependencyUnavailableException.of(SERVICE, status, e);
    }
    if (status < CLIENT_ERROR) {
      return DependencyUnavailableException.unusableAnswer(SERVICE,
        "a %d with a body that cannot be read".formatted(status), e);
    }
    return DependencyRefusedException.refused(SERVICE, status, e.error().map(ApiError::code).orElse(null), e);
  }

}
