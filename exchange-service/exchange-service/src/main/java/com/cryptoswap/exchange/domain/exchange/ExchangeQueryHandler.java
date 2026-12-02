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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Reads Exchanges, and for the Ops Console an Exchange's Postings and compliance record from the services that
// hold them (#36); changes nothing.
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

  // A Status matches the Exchanges whose current Stage maps to it (ADR-0011), so the mapping lives only in
  // Exchange.Stage. A Status no Stage maps to yet matches nothing, and the view is not read.
  @Transactional(readOnly = true)
  public ExchangeSummaryPage search(ListExchangesQuery query) {
    var status = query.status();
    if (status == null) {
      return exchanges.search(query, null);
    }
    var stages = Arrays.stream(Exchange.Stage.values())
      .filter(stage -> stage.status() == status)
      .collect(Collectors.toUnmodifiableSet());
    if (stages.isEmpty()) {
      return new ExchangeSummaryPage(List.of(), query.page(), query.size(), 0);
    }
    return exchanges.search(query, Set.copyOf(stages));
  }

  // Not transactional: the Exchange is checked in its own read, then ledger-service is called with no
  // transaction or connection held (Architecture standard, transaction boundaries). An unknown Exchange is
  // answered without calling ledger-service.
  public PostingPage postingsOf(ListPostingsQuery query) {
    requireExchange(query.exchangeId());
    return postings.postingsOf(query);
  }

  // As postingsOf, for compliance-service.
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
