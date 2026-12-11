package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;
import lombok.RequiredArgsConstructor;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExchangeQueryHandler {

  private final ExchangeRepository exchanges;
  private final PostingProvider postings;
  private final ComplianceRecordProvider complianceRecords;

  @Transactional(readOnly = true)
  public Exchange get(UUID exchangeId) {
    return exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
  }

  @Transactional(readOnly = true)
  public ExchangeSummaryPage search(ListExchangesQuery query) {
    var status = query.status();
    if (status == null) {
      return exchanges.search(query, null);
    }
    var stages = Arrays.stream(Exchange.Stage.values())
      .filter(stage -> stage.status() == status)
      .collect(Collectors.toUnmodifiableSet());
    return exchanges.search(query, new StatusFilter(Set.copyOf(stages), status == Exchange.Status.VERIFYING,
      status == Exchange.Status.REFUND_PENDING));
  }

  public PostingPage postingsOf(ListPostingsQuery query) {
    requireExchange(query.exchangeId());
    return postings.postingsOf(query);
  }

  public ComplianceRecord complianceRecordOf(UUID exchangeId) {
    requireExchange(exchangeId);
    return complianceRecords.complianceRecordOf(exchangeId);
  }

  private void requireExchange(UUID exchangeId) {
    if (!exchanges.existsByPublicId(exchangeId)) {
      throw ExchangeNotFoundException.of(exchangeId);
    }
  }
}
