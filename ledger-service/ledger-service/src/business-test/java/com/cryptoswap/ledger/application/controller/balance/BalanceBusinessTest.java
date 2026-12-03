package com.cryptoswap.ledger.application.controller.balance;

import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_REQUESTS;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_RESULTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.ledger.BusinessTest;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.client.LedgerServiceException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalServerPort;

// A deposit, then its sweep to the Venue, read back as balances through ledger-service-client. The class has its
// own context and database (BusinessTest is @DirtiesContext), so the balances start at zero.
class BalanceBusinessTest extends BusinessTest {

  @Autowired
  BalanceBusinessTest(@LocalServerPort int port, KafkaConnectionDetails kafkaConnection) {
    super(port, kafkaConnection);
  }

  @Test
  void shouldHoldCustodyAndVenueBalancesComparableWithTheVendorsOwn() {
    // given
    var exchangeId = UUID.randomUUID();
    var deposit = postingRequestedEventBuilder().exchangeId(exchangeId).reference("deposit:" + exchangeId).build();
    var sweep = postingRequestedEventBuilder().exchangeId(exchangeId).reference("sweep:" + exchangeId)
      .description("Swept to the Venue")
      .entries(List.of(debit(Account.VENUE, Asset.BTC, "0.5"), credit(Account.CUSTODY, Asset.BTC, "0.5")))
      .build();

    // when
    kafka.send(POSTING_REQUESTS, exchangeId.toString(), deposit);
    awaitResults(exchangeId, 1);
    var afterDeposit = client.findBalances(null, Asset.BTC);
    kafka.send(POSTING_REQUESTS, exchangeId.toString(), sweep);
    awaitResults(exchangeId, 2);
    var afterSweep = client.findBalances(null, Asset.BTC);

    // then
    assertThat(afterDeposit).containsExactly(
      balance(Account.CUSTODY, "0.50000000"),
      balance(Account.VENUE, "0.00000000"),
      balance(Account.HOLDING_WALLET, "0.00000000"),
      balance(Account.NETWORK_FEES, "0.00000000"),
      balance(Account.VENUE_FEES, "0.00000000"),
      balance(Account.MARGIN, "0.00000000"),
      balance(Account.OWED_TO_GUESTS, "0.50000000"),
      balance(Account.OWED_TO_UNKNOWN_SENDERS, "0.00000000"));
    assertThat(afterSweep).containsExactly(
      balance(Account.CUSTODY, "0.00000000"),
      balance(Account.VENUE, "0.50000000"),
      balance(Account.HOLDING_WALLET, "0.00000000"),
      balance(Account.NETWORK_FEES, "0.00000000"),
      balance(Account.VENUE_FEES, "0.00000000"),
      balance(Account.MARGIN, "0.00000000"),
      balance(Account.OWED_TO_GUESTS, "0.50000000"),
      balance(Account.OWED_TO_UNKNOWN_SENDERS, "0.00000000"));
    assertThat(client.findBalances(Account.VENUE, Asset.ETH)).containsExactly(
      new AccountBalanceResponse(Account.VENUE, Asset.ETH, new BigDecimal("0.000000000000000000")));
    assertThat(client.findBalances(null, null)).hasSize(32);
  }

  @Test
  void shouldRefuseAPageLargerThanTheMaximum() {
    // when / then
    assertThatThrownBy(() -> client.findPostingsOfExchange(UUID.randomUUID(), 0, 101))
      .isInstanceOfSatisfying(LedgerServiceException.class, exception -> {
        assertThat(exception.httpStatus()).isEqualTo(400);
        assertThat(exception.error()).hasValueSatisfying(error -> assertThat(error.code()).isEqualTo("CSW-LED-0001"));
      });
  }

  private static AccountBalanceResponse balance(Account account, String balance) {
    return new AccountBalanceResponse(account, Asset.BTC, new BigDecimal(balance));
  }

  private void awaitResults(UUID exchangeId, int count) {
    await().atMost(Duration.ofSeconds(60))
      .until(() -> kafka.records(POSTING_RESULTS, exchangeId.toString()).size() >= count);
  }
}
