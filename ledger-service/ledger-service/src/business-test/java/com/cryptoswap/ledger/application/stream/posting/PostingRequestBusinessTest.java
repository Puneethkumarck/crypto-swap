package com.cryptoswap.ledger.application.stream.posting;

import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static com.cryptoswap.ledger.api.model.PostingFixtures.unassignedPostingRequestedEventBuilder;
import static com.cryptoswap.ledger.api.model.PostingFixtures.writeOffPostingRequestedEventBuilder;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_REQUESTS;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_REQUESTS_DLQ;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_RESULTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.ledger.BusinessTest;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

class PostingRequestBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(60);

  private final String managementUrl;

  @Autowired
  PostingRequestBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    KafkaConnectionDetails kafkaConnection) {
    super(port, kafkaConnection);
    this.managementUrl = "http://localhost:" + managementPort;
  }

  @Test
  void shouldPostABalancedRequestAndReportItKeyedByTheExchangeId() {
    // given
    var request = requestFor(UUID.randomUUID()).build();

    // when
    publish(request);

    // then
    var result = awaitResults(request.exchangeId(), 1).getFirst();
    var postings = client.findPostingsOfExchange(request.exchangeId(), 0, 20);
    assertThat(postings.items()).hasSize(1);
    assertThat(result).isEqualTo(new PostingProcessedEvent(request.exchangeId(), null, request.reference(),
      PostingOutcome.POSTED, postings.items().getFirst().postingId(), null));
    assertThat(kafka.records(POSTING_RESULTS, request.exchangeId().toString())).hasSize(1);
  }

  @Test
  void shouldPostARequestWithADepositAddressAndReportItKeyedByTheAddress() {
    // given
    var address = "0x" + UUID.randomUUID().toString().replace("-", "") + "00000000";
    var request = unassignedPostingRequestedEventBuilder().depositAddress(address)
      .reference("unassigned:" + address)
      .entries(List.of(debit(Account.CUSTODY, Asset.ETH, "0.5"),
        credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.ETH, "0.5")))
      .build();
    var owedBefore = owedToUnknownSendersInEth();

    // when
    kafka.send(POSTING_REQUESTS, address, request);

    // then
    var results = await().atMost(WAIT).until(
      () -> kafka.values(POSTING_RESULTS, address, PostingProcessedEvent.class), found -> !found.isEmpty());
    assertThat(results).usingRecursiveFieldByFieldElementComparatorIgnoringFields("postingId")
      .containsExactly(new PostingProcessedEvent(null, address, request.reference(), PostingOutcome.POSTED,
        UUID.randomUUID(), null));
    assertThat(owedToUnknownSendersInEth()).isEqualByComparingTo(owedBefore.add(new BigDecimal("0.5")));
  }

  @Test
  void shouldPostAWriteOffToLossesAndReportIt() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = writeOffPostingRequestedEventBuilder().exchangeId(exchangeId)
      .reference(UUID.randomUUID() + ":WRITE_OFF_POSTING_TRIGGERED")
      .build();
    var lostBefore = lossesInBtc();

    // when
    publish(request);

    // then
    var result = awaitResults(exchangeId, 1).getFirst();
    var postings = client.findPostingsOfExchange(exchangeId, 0, 20);
    assertThat(result).isEqualTo(new PostingProcessedEvent(exchangeId, null, request.reference(),
      PostingOutcome.POSTED, postings.items().getFirst().postingId(), null));
    assertThat(postings.items().getFirst().entries()).containsExactly(
      debit(Account.LOSSES, Asset.BTC, "0.01000000"), credit(Account.CUSTODY, Asset.BTC, "0.01000000"));
    assertThat(lossesInBtc()).isEqualByComparingTo(lostBefore.add(new BigDecimal("0.01")));
  }

  @Test
  void shouldRefuseAnUnbalancedRequestAndPostNothing() {
    // given
    var request = requestFor(UUID.randomUUID()).entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();

    // when
    publish(request);

    // then
    assertThat(awaitResults(request.exchangeId(), 1)).containsExactly(new PostingProcessedEvent(request.exchangeId(),
      null, request.reference(), PostingOutcome.REFUSED, null, RefusalReason.UNBALANCED));
    assertThat(client.findPostingsOfExchange(request.exchangeId(), 0, 20).totalItems()).isZero();
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalPlacesThanItsAsset() {
    // given
    var request = requestFor(UUID.randomUUID()).entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.000000001"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.000000001")))
      .build();

    // when
    publish(request);

    // then
    assertThat(awaitResults(request.exchangeId(), 1)).extracting(PostingProcessedEvent::refusalReason)
      .containsExactly(RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS);
  }

  @Test
  void shouldPostARedeliveredRequestOnceAndReportItOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = requestFor(exchangeId).build();
    var marker = requestFor(exchangeId).reference("marker:" + exchangeId).build();

    // when
    publish(request);
    publish(request);
    publish(marker);

    // then
    var results = awaitResults(exchangeId, 2);
    assertThat(results).extracting(PostingProcessedEvent::reference)
      .containsExactly(request.reference(), marker.reference());
    assertThat(client.findPostingsOfExchange(exchangeId, 0, 20).items())
      .extracting(posting -> posting.reference())
      .containsExactly(request.reference(), marker.reference());
  }

  @Test
  void shouldReportARedeliveredRefusedRequestOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = requestFor(exchangeId).entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();
    var marker = requestFor(exchangeId).reference("marker:" + exchangeId).build();

    // when
    publish(request);
    publish(request);
    publish(marker);

    // then
    assertThat(awaitResults(exchangeId, 2)).extracting(PostingProcessedEvent::outcome)
      .containsExactly(PostingOutcome.REFUSED, PostingOutcome.POSTED);
  }

  @Test
  void shouldDeadLetterAReferenceReusedWithDifferentEntries() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var request = requestFor(exchangeId).build();
    var reused = request.toBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.6"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.6"))).build();
    var marker = requestFor(exchangeId).reference("marker:" + exchangeId).build();
    var deadLettersBefore = deadLetters();

    // when
    publish(request);
    publish(reused);
    publish(marker);

    // then
    assertThat(awaitResults(exchangeId, 2)).extracting(PostingProcessedEvent::reference)
      .containsExactly(request.reference(), marker.reference());
    assertThat(client.findPostingsOfExchange(exchangeId, 0, 20).totalItems()).isEqualTo(2);
    awaitDeadLetter(exchangeId, deadLettersBefore);
  }

  @Test
  void shouldDeadLetterARequestThatBreaksTheContract() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var request = requestFor(exchangeId).entries(List.of(debit(Account.CUSTODY, Asset.BTC, "0.5"))).build();
    var deadLettersBefore = deadLetters();

    // when
    publish(request);

    // then
    awaitDeadLetter(exchangeId, deadLettersBefore);
    assertThat(kafka.records(POSTING_RESULTS, exchangeId.toString())).isEmpty();
    assertThat(client.findPostingsOfExchange(exchangeId, 0, 20).totalItems()).isZero();
  }

  @Test
  void shouldDeadLetterARequestWithNeitherAnExchangeIdNorADepositAddress() throws Exception {
    // given
    var key = UUID.randomUUID();
    var deadLettersBefore = deadLetters();

    // when
    kafka.sendText(POSTING_REQUESTS, key.toString(), """
      {"reference": "r-%s", "description": "Deposit received", "entries": [
        {"account": "CUSTODY", "side": "DEBIT", "asset": "BTC", "amount": 0.5},
        {"account": "OWED_TO_GUESTS", "side": "CREDIT", "asset": "BTC", "amount": 0.5}]}
      """.formatted(key));

    // then
    awaitDeadLetter(key, deadLettersBefore);
  }

  @Test
  void shouldDeadLetterARequestNamingAnUnknownAccount() throws Exception {
    // given
    var key = UUID.randomUUID();
    var deadLettersBefore = deadLetters();

    // when
    kafka.sendText(POSTING_REQUESTS, key.toString(), """
      {"exchangeId": "%s", "reference": "r-%s", "description": "Deposit received", "entries": [
        {"account": "TREASURY", "side": "DEBIT", "asset": "BTC", "amount": 0.5},
        {"account": "OWED_TO_GUESTS", "side": "CREDIT", "asset": "BTC", "amount": 0.5}]}
      """.formatted(key, key));

    // then
    awaitDeadLetter(key, deadLettersBefore);
    assertThat(client.findPostingsOfExchange(key, 0, 20).totalItems()).isZero();
  }

  @Test
  void shouldDeadLetterARecordThatIsNotJson() throws Exception {
    // given
    var key = UUID.randomUUID();
    var deadLettersBefore = deadLetters();

    // when
    kafka.sendText(POSTING_REQUESTS, key.toString(), "not a posting request");

    // then
    awaitDeadLetter(key, deadLettersBefore);
  }

  @Test
  void shouldPageThePostingsOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var first = requestFor(exchangeId).reference("first:" + exchangeId).build();
    var second = requestFor(exchangeId).reference("second:" + exchangeId).description("Sweep").entries(List.of(
      debit(Account.VENUE, Asset.BTC, "0.5"), credit(Account.CUSTODY, Asset.BTC, "0.5"))).build();
    var third = requestFor(exchangeId).reference("third:" + exchangeId).build();
    var other = requestFor(UUID.randomUUID()).build();

    // when
    publish(first);
    publish(second);
    publish(third);
    publish(other);
    awaitResults(exchangeId, 3);

    // then
    var page = client.findPostingsOfExchange(exchangeId, 0, 2);
    assertThat(page.items()).extracting(posting -> posting.reference())
      .containsExactly(first.reference(), second.reference());
    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.items().get(1).entries()).containsExactly(
      debit(Account.VENUE, Asset.BTC, "0.50000000"), credit(Account.CUSTODY, Asset.BTC, "0.50000000"));
    assertThat(client.findPostingsOfExchange(exchangeId, 1, 2).items()).extracting(posting -> posting.reference())
      .containsExactly(third.reference());
  }

  private static PostingRequestedEvent.PostingRequestedEventBuilder requestFor(UUID exchangeId) {
    return postingRequestedEventBuilder().exchangeId(exchangeId).reference("deposit-received:" + exchangeId);
  }

  private BigDecimal owedToUnknownSendersInEth() {
    return client.findBalances(Account.OWED_TO_UNKNOWN_SENDERS, Asset.ETH).getFirst().balance();
  }

  private BigDecimal lossesInBtc() {
    return client.findBalances(Account.LOSSES, Asset.BTC).getFirst().balance();
  }

  private void publish(PostingRequestedEvent request) {
    kafka.send(POSTING_REQUESTS, request.exchangeId().toString(), request);
  }

  private List<PostingProcessedEvent> awaitResults(UUID exchangeId, int count) {
    return await().atMost(WAIT).until(
      () -> kafka.values(POSTING_RESULTS, exchangeId.toString(), PostingProcessedEvent.class),
      results -> results.size() >= count);
  }

  private void awaitDeadLetter(UUID key, double deadLettersBefore) {
    await().atMost(WAIT).untilAsserted(() -> {
      assertThat(kafka.records(POSTING_REQUESTS_DLQ, key.toString())).hasSize(1);
      assertThat(deadLetters()).isEqualTo(deadLettersBefore + 1);
    });
  }

  private double deadLetters() throws Exception {
    try (var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      var body = http.send(HttpRequest.newBuilder(URI.create(managementUrl + "/actuator/prometheus")).build(),
        BodyHandlers.ofString()).body();
      var matcher = Pattern.compile("(?m)^messaging_dlq_messages_total\\{[^}]*queue=\"" + POSTING_REQUESTS
        + "\"[^}]*} ([0-9.E+-]+)$").matcher(body);
      return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0;
    }
  }
}
