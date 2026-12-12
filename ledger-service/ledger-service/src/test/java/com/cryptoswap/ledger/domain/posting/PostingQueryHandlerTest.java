package com.cryptoswap.ledger.domain.posting;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingOf;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.AccountBalance;
import com.cryptoswap.ledger.domain.posting.model.core.NetBalance;
import com.cryptoswap.ledger.domain.posting.model.core.PostingPage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostingQueryHandlerTest {

  @Mock
  private PostingRepository postingRepository;

  @InjectMocks
  private PostingQueryHandler handler;

  @Test
  void shouldReportEveryAccountInEveryAssetWithZeroWhereNothingWasPosted() {
    // given
    given(postingRepository.findNetBalances()).willReturn(List.of(
      new NetBalance(Account.CUSTODY, new CryptoAmount(new BigDecimal("0.500000000000000000"), Asset.BTC)),
      new NetBalance(Account.OWED_TO_GUESTS, new CryptoAmount(new BigDecimal("-0.500000000000000000"), Asset.BTC))));
    var expected = new ArrayList<AccountBalance>();
    for (var account : Account.values()) {
      for (var asset : Asset.values()) {
        var net = asset != Asset.BTC ? BigDecimal.ZERO : switch (account) {
          case CUSTODY -> new BigDecimal("0.5");
          case OWED_TO_GUESTS -> new BigDecimal("-0.5");
          default -> BigDecimal.ZERO;
        };
        expected.add(AccountBalance.of(account, asset, net));
      }
    }

    // when
    var actual = handler.findBalances(null, null);

    // then
    assertThat(actual).hasSize(36).usingRecursiveFieldByFieldElementComparator().containsExactlyElementsOf(expected);
    assertThat(actual.getFirst().balance().value().toPlainString()).isEqualTo("0.50000000");
  }

  @Test
  void shouldNarrowToOneAccountAndOneAsset() {
    // given
    given(postingRepository.findNetBalances()).willReturn(List.of(
      new NetBalance(Account.VENUE, new CryptoAmount(new BigDecimal("10"), Asset.ETH)),
      new NetBalance(Account.VENUE, new CryptoAmount(new BigDecimal("1"), Asset.BTC))));

    // when
    var actual = handler.findBalances(Account.VENUE, Asset.ETH);

    // then
    assertThat(actual).usingRecursiveFieldByFieldElementComparator()
      .containsExactly(AccountBalance.of(Account.VENUE, Asset.ETH, new BigDecimal("10")));
  }

  @Test
  void shouldNarrowToOneAccountInEveryAsset() {
    // given
    given(postingRepository.findNetBalances()).willReturn(List.of());

    // when
    var actual = handler.findBalances(Account.MARGIN, null);

    // then
    assertThat(actual).extracting(AccountBalance::asset).containsExactly(Asset.values());
  }

  @Test
  void shouldNarrowToOneAssetInEveryAccount() {
    // given
    given(postingRepository.findNetBalances()).willReturn(List.of());

    // when
    var actual = handler.findBalances(null, Asset.USDC);

    // then
    assertThat(actual).extracting(AccountBalance::account).containsExactly(Account.values());
  }

  @Test
  void shouldReadThePostingsOfAnExchange() {
    // given
    var page = new PostingPage(List.of(postingOf(postingRequestBuilder().build())), 1, 5, 6);
    given(postingRepository.findByExchangeId(SOME_EXCHANGE_ID, 1, 5)).willReturn(page);

    // when
    var actual = handler.findPostingsOfExchange(SOME_EXCHANGE_ID, 1, 5);

    // then
    assertThat(actual).isEqualTo(page);
  }
}
