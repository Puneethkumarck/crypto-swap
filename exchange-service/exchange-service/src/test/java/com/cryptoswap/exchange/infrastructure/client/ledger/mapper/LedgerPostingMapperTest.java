package com.cryptoswap.exchange.infrastructure.client.ledger.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.somePostingPage;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTED_AT;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_PAGE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class LedgerPostingMapperTest {

  private final LedgerPostingMapper mapper = Mappers.getMapper(LedgerPostingMapper.class);

  @Test
  void shouldMapAPageOfPostingsWithTheirEntries() {
    // when
    var actual = mapper.toDomain(somePostingPage(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_POSTING_PAGE);
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalPlacesThanItsAsset() {
    // given
    var posting = new PostingResponse(SOME_POSTING_ID, SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, "Deposit received",
      SOME_POSTED_AT, List.of(debit(Account.CUSTODY, Asset.BTC, "0.123456789")));

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(posting)).isInstanceOf(IllegalArgumentException.class);
  }
}
