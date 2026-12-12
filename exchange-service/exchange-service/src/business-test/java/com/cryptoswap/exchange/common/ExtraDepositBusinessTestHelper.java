package com.cryptoswap.exchange.common;

import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.Asset;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public class ExtraDepositBusinessTestHelper implements AutoCloseable {

  private static final Duration PATIENCE = Duration.ofSeconds(60);

  private final ObjectMapper objectMapper;
  private final ExchangeBusinessTestHelper helper;
  private final KafkaTestTopic postingRequests;
  private final KafkaTestTopic transferRequests;
  private final KafkaTestTopic screeningRequests;
  private final KafkaTestTopic addressScreeningRequests;
  private final KafkaTestTopic watchRequests;
  private final KafkaTestTopic orderRequests;
  private final KafkaTestTopic withdrawRequests;

  public ExtraDepositBusinessTestHelper(TestContext context, ObjectMapper objectMapper,
    ExchangeBusinessTestHelper helper) {
    this.objectMapper = objectMapper;
    this.helper = helper;
    this.postingRequests = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    this.transferRequests = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.TRANSFER_REQUESTS);
    this.screeningRequests = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    this.addressScreeningRequests = new KafkaTestTopic(context.kafkaBrokers(), context.addressScreeningRequests());
    this.watchRequests = new KafkaTestTopic(context.kafkaBrokers(), context.watchRequests());
    this.orderRequests = new KafkaTestTopic(context.kafkaBrokers(), context.orderRequests());
    this.withdrawRequests = new KafkaTestTopic(context.kafkaBrokers(), context.withdrawRequests());
  }

  public static String referenceOf(ExchangeResponse created, String transferId, String step) {
    return created.exchangeId() + ":X" + ExtraDeposit.referenceHashOf(transferId) + ":" + step;
  }

  public static DepositNotification depositOf(ExchangeResponse created, String transferId, AssetCode asset,
    String amount, int confirmations) {
    return new DepositNotification(created.exchangeId(), created.depositAddress(), transferId, "0x" + transferId,
      confirmations, asset, new BigDecimal(amount), Instant.now());
  }

  public ExchangeResponse payoutRequested() {
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingRequests.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningRequests.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferRequests.await(keyedBy(created), 1, PATIENCE);
    helper.publishSweepCompleted(created);
    watchRequests.await(keyedBy(created), 1, PATIENCE);
    helper.publishCredited(created);
    helper.publishSweepPosted(created);
    orderRequests.await(keyedBy(created), 1, PATIENCE);
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId())
      .sold(amountOf("0.5", Asset.BTC))
      .unfilled(amountOf("0", Asset.BTC))
      .tradableRemainder(amountOf("0", Asset.BTC))
      .proceeds(amountOf("8.1234", Asset.ETH))
      .venueFee(amountOf("0.0081234", Asset.ETH))
      .build());
    helper.publishPosted(posting(created, venueOrderPostingReference(created.exchangeId(), 1)));
    withdrawRequests.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  public PostingRequestedEvent posting(ExchangeResponse created, String reference) {
    var records = postingRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference()), 1,
      PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), PostingRequestedEvent.class);
  }

  public List<PostingRequestedEvent> postingsNamed(ExchangeResponse created, String referencePrefix,
    Duration wait) {
    return postingRequests.readFor(record -> keyedBy(created).test(record) && objectMapper.readValue(record.value(),
      PostingRequestedEvent.class).reference().startsWith(referencePrefix), wait).stream()
      .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .toList();
  }

  public DepositScreeningRequest screeningRequest(ExchangeResponse created, String reference) {
    var records = screeningRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), DepositScreeningRequest.class).reference()),
      1, PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), DepositScreeningRequest.class);
  }

  public AddressScreeningRequest addressScreeningRequest(ExchangeResponse created, String reference) {
    var records = addressScreeningRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), AddressScreeningRequest.class).reference()),
      1, PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), AddressScreeningRequest.class);
  }

  public AddressScreeningRequest publishExtraDepositRefundCleared(ExchangeResponse created, String transferId) {
    return publishExtraDepositRefundDecision(created, transferId, 1, Decision.PROCEED);
  }

  public AddressScreeningRequest publishExtraDepositRefundDecision(ExchangeResponse created, String transferId,
    int number, Decision decision) {
    var request = addressScreeningRequest(created, referenceOf(created, transferId, "ADDRESS:" + number));
    helper.publishAddressDecision(created, request.reference(), decision);
    return request;
  }

  public int transferRequestsWithin(ExchangeResponse created, Duration within) {
    return transferRequests.readFor(keyedBy(created), within).size();
  }

  public RequestTransferCommand transferRequest(ExchangeResponse created, String reference) {
    var records = transferRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), RequestTransferCommand.class)
        .idempotencyReference()),
      1, PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), RequestTransferCommand.class);
  }

  @Override
  public void close() {
    withdrawRequests.close();
    orderRequests.close();
    watchRequests.close();
    addressScreeningRequests.close();
    screeningRequests.close();
    transferRequests.close();
    postingRequests.close();
  }
}
