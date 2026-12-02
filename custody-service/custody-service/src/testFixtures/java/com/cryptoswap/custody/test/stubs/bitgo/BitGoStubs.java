package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;

import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.application.config.BitGoProperties.HoldingWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoAddWebhookRequest;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoAddressResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoFeeEstimateResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoSendCoinsResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoTransferResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoVerifyAddressResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoWebhooksResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

// BitGo Express as custody-service's test profile configures it (application-test.yml).
public class BitGoStubs {

  public static final String ACCESS_TOKEN = "test-bitgo-token";
  public static final String BTC_COIN = "btc";
  public static final String ETH_COIN = "eth";
  public static final String BTC_WALLET_ID = "0123456789abcdef0123456789abcdef";
  public static final String ETH_WALLET_ID = "fedcba9876543210fedcba9876543210";
  public static final CreateAddressCall BTC_ADDRESS_CALL = new CreateAddressCall(BTC_COIN, BTC_WALLET_ID);
  public static final CreateAddressCall ETH_ADDRESS_CALL = new CreateAddressCall(ETH_COIN, ETH_WALLET_ID);
  public static final String USDT_COIN = "usdt";
  public static final String USDC_COIN = "usdc";
  public static final String RECEIVE = "receive";
  public static final String SEND = "send";
  public static final String UNCONFIRMED = "unconfirmed";
  public static final String CONFIRMED = "confirmed";
  public static final String BTC_PASSPHRASE = "test-btc-passphrase";
  public static final String ETH_PASSPHRASE = "test-eth-passphrase";
  public static final HoldingWallet BTC_HOLDING = new HoldingWallet("1111111111111111aaaaaaaaaaaaaaaa",
    "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy", "test-btc-holding-passphrase");
  public static final HoldingWallet ETH_HOLDING = new HoldingWallet("2222222222222222bbbbbbbbbbbbbbbb",
    "0xFb6916095ca1df60bB79Ce92cE3Ea74c37c5d359", "test-eth-holding-passphrase");
  public static final long BTC_FEE_ESTIMATE_BYTES = 250;
  public static final long ETH_FEE_ESTIMATE_GAS = 100_000;
  public static final long ERC20_FEE_ESTIMATE_GAS = 150_000;
  // The wallets as application-test.yml configures them, over the base application.yml.
  public static final Map<Asset, BitGoWallet> TEST_WALLETS = Map.of(
    Asset.BTC, new BitGoWallet(BTC_COIN, null, BTC_WALLET_ID, BTC_PASSPHRASE, BTC_HOLDING, BTC_FEE_ESTIMATE_BYTES),
    Asset.ETH, new BitGoWallet(ETH_COIN, null, ETH_WALLET_ID, ETH_PASSPHRASE, ETH_HOLDING, ETH_FEE_ESTIMATE_GAS),
    Asset.USDT_ERC20, new BitGoWallet(ETH_COIN, USDT_COIN, ETH_WALLET_ID, ETH_PASSPHRASE, ETH_HOLDING,
      ERC20_FEE_ESTIMATE_GAS),
    Asset.USDC_ERC20, new BitGoWallet(ETH_COIN, USDC_COIN, ETH_WALLET_ID, ETH_PASSPHRASE, ETH_HOLDING,
      ERC20_FEE_ESTIMATE_GAS));
  public static final String OUR_WEBHOOK_URL = "https://custody.crypto-swap.invalid/webhooks/bitgo/transfers";
  public static final WebhooksCall BTC_WEBHOOKS = new WebhooksCall(BTC_COIN, BTC_WALLET_ID, false);
  public static final WebhooksCall ETH_WEBHOOKS = new WebhooksCall(ETH_COIN, ETH_WALLET_ID, true);
  public static final WebhooksCall BTC_HOLDING_WEBHOOKS = new WebhooksCall(BTC_COIN, BTC_HOLDING.walletId(), false);
  public static final WebhooksCall ETH_HOLDING_WEBHOOKS = new WebhooksCall(ETH_COIN, ETH_HOLDING.walletId(), true);

  private static final String REDIRECT_TARGET = "/redirected/sendcoins";

  private final ObjectMapper objectMapper;
  private final WireMockServer server;
  private final CreateAddressStubDefinition createAddress;
  private final VerifyAddressStubDefinition verifyAddress;
  private final GetTransferStubDefinition getTransfer;
  private final SendCoinsStubDefinition sendCoins;
  private final GetTransferBySequenceIdStubDefinition getBySequenceId;
  private final FeeEstimateStubDefinition feeEstimate;
  private final ListWebhooksStubDefinition listWebhooks;
  private final AddWebhookStubDefinition addWebhook;
  private final RemoveWebhookStubDefinition removeWebhook;

  public BitGoStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
    this.createAddress = new CreateAddressStubDefinition(objectMapper, server);
    this.verifyAddress = new VerifyAddressStubDefinition(objectMapper, server);
    this.getTransfer = new GetTransferStubDefinition(objectMapper, server);
    this.sendCoins = new SendCoinsStubDefinition(objectMapper, server);
    this.getBySequenceId = new GetTransferBySequenceIdStubDefinition(objectMapper, server);
    this.feeEstimate = new FeeEstimateStubDefinition(objectMapper, server);
    this.listWebhooks = new ListWebhooksStubDefinition(objectMapper, server);
    this.addWebhook = new AddWebhookStubDefinition(objectMapper, server);
    this.removeWebhook = new RemoveWebhookStubDefinition(objectMapper, server);
  }

  // A send BitGo accepted: its transfer with the hash and the fee in base units of the fee's Asset.
  public static BitGoSendCoinsResponse sent(String coin, String walletId, String transferId, String txid,
    @Nullable String feeString) {
    return new BitGoSendCoinsResponse("signed", txid, sentTransfer(coin, walletId, transferId, txid, "signed",
      feeString), null);
  }

  public static BitGoTransferResponse sentTransfer(String coin, String walletId, String transferId,
    @Nullable String txid, String state, @Nullable String feeString) {
    return sentTransfer(coin, walletId, transferId, txid, state, feeString, null);
  }

  // A send as BitGo's get-transfer route reports it, made under the sequenceId.
  public static BitGoTransferResponse sentTransfer(String coin, String walletId, String transferId,
    @Nullable String txid, String state, @Nullable String feeString, @Nullable String sequenceId) {
    return new BitGoTransferResponse(transferId, coin, walletId, txid, 0, state, SEND, feeString, List.of(), sequenceId,
      null, null, null);
  }

  // A send under the sequenceId that BitGo reports replaced by the transfer replacementId, whose
  // hash is replacementTxid: the transaction ID at the top, the transfer ID in metadata.
  public static BitGoTransferResponse replacedSend(String coin, String walletId, String transferId, String txid,
    @Nullable String sequenceId, String replacementId, String replacementTxid) {
    return new BitGoTransferResponse(transferId, coin, walletId, txid, 0, "replaced", SEND, "1000", List.of(),
      sequenceId, List.of(replacementTxid), null,
      List.of(new BitGoTransferResponse.Metadata("replacedBy", replacementId)));
  }

  // A send that replaced the transfer replacedId (hash replacedTxid), under no sequenceId.
  public static BitGoTransferResponse replacementSend(String coin, String walletId, String transferId, String txid,
    String state, @Nullable String feeString, String replacedId, String replacedTxid) {
    return new BitGoTransferResponse(transferId, coin, walletId, txid, 0, state, SEND, feeString, List.of(), null, null,
      List.of(replacedTxid), List.of(new BitGoTransferResponse.Metadata("replaces", replacedId)));
  }

  public void stubSendCoins(SendCoinsCall call, BitGoSendCoinsResponse response) {
    sendCoins.respondsWith(call, response);
  }

  public void stubSendCoins(SendCoinsCall call, HttpStatus status) {
    sendCoins.respondsWith(call, status, Map.of("error", "insufficient balance", "name", "Invalid"));
  }

  // A refusal with BitGo's error code (name) beside its human-readable message.
  public void stubSendCoinsRefusing(SendCoinsCall call, HttpStatus status, String name) {
    sendCoins.respondsWith(call, status, Map.of("error", "the send is refused", "name", name, "requestId", "r1"));
  }

  // BitGo answers the first send 503, then refuses each later one with the error code.
  public void stubSendCoinsFailingOnceThenRefusing(SendCoinsCall call, HttpStatus status, String name) {
    var scenario = "send " + call;
    server.stubFor(sendCoins.requestMatcher(call).inScenario(scenario).whenScenarioStateIs(STARTED)
      .willSetStateTo("failed once").willReturn(aResponse().withStatus(HttpStatus.SERVICE_UNAVAILABLE.value())));
    server.stubFor(sendCoins.requestMatcher(call).inScenario(scenario).whenScenarioStateIs("failed once")
      .willReturn(aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json")
        .withBody(objectMapper.writeValueAsString(Map.of("error", "the send is refused", "name", name)))));
  }

  public void stubSendCoinsAnswering(SendCoinsCall call, HttpStatus status, String body) {
    server.stubFor(sendCoins.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  // The id BitGo gives a webhook in these stubs: one per confirmation count, unless a test names
  // another.
  public static String webhookId(int numConfirmations) {
    return "%032x".formatted(numConfirmations + 1);
  }

  // A webhook as BitGo's wallet webhook listing reports it.
  public static BitGoWebhooksResponse.Webhook webhook(String type, String url, @Nullable Integer numConfirmations,
    boolean allToken, String state) {
    return webhook(webhookId(numConfirmations == null ? 0 : numConfirmations), type, url, numConfirmations, allToken,
      state);
  }

  public static BitGoWebhooksResponse.Webhook webhook(@Nullable String id, String type, String url,
    @Nullable Integer numConfirmations, boolean allToken, String state) {
    return new BitGoWebhooksResponse.Webhook(id, type, url, numConfirmations, allToken, state);
  }

  // An active transfer webhook calling custody-service's route.
  public static BitGoWebhooksResponse.Webhook ourWebhook(int numConfirmations, boolean allToken) {
    return webhook("transfer", OUR_WEBHOOK_URL, numConfirmations, allToken, "active");
  }

  // The webhooks each wallet needs with the test profile's counts: BTC 2; ETH, USDT and USDC 12.
  public static List<BitGoWebhooksResponse.Webhook> btcWebhooksNeeded() {
    return List.of(ourWebhook(0, false), ourWebhook(2, false));
  }

  public static List<BitGoWebhooksResponse.Webhook> ethWebhooksNeeded() {
    return List.of(ourWebhook(0, true), ourWebhook(12, true));
  }

  private static BitGoWebhooksResponse listing(List<BitGoWebhooksResponse.Webhook> webhooks) {
    return new BitGoWebhooksResponse(new ArrayList<BitGoWebhooksResponse.@Nullable Webhook>(webhooks));
  }

  public void stubListWebhooks(WebhooksCall call, List<BitGoWebhooksResponse.Webhook> webhooks) {
    listWebhooks.respondsWith(call, listing(webhooks));
  }

  // Each call lists the next answer, as BitGo's does once webhooks are added.
  public void stubListWebhooksReports(WebhooksCall call, List<List<BitGoWebhooksResponse.Webhook>> reports) {
    var scenario = "webhooks of " + call;
    for (int i = 0; i < reports.size(); i++) {
      var state = i == 0 ? STARTED : "listed " + i;
      var mapping = listWebhooks.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willReturn(okJson(objectMapper.writeValueAsString(listing(reports.get(i)))));
      server.stubFor(i == reports.size() - 1 ? mapping : mapping.willSetStateTo("listed " + (i + 1)));
    }
  }

  public void stubListWebhooks(WebhooksCall call, HttpStatus status) {
    listWebhooks.respondsWith(call, status, Map.of("error", "upstream failure", "name", "Error"));
  }

  public void stubListWebhooksAnswering(WebhooksCall call, HttpStatus status, String body) {
    server.stubFor(listWebhooks.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubSendCoinsConnectionReset(SendCoinsCall call) {
    server.stubFor(sendCoins.requestMatcher(call).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  // BitGo takes the send and closes the connection without answering.
  public void stubSendCoinsEmptyResponse(SendCoinsCall call) {
    server.stubFor(sendCoins.requestMatcher(call).willReturn(aResponse().withFault(Fault.EMPTY_RESPONSE)));
  }

  // BitGo, or a proxy in front of it, answers the send with a redirect. What it points at answers
  // any method with a sent transfer, so a client that follows it would report the send made.
  public void stubSendCoinsRedirecting(SendCoinsCall call, HttpStatus status, BitGoSendCoinsResponse elsewhere) {
    server.stubFor(sendCoins.requestMatcher(call)
      .willReturn(aResponse().withStatus(status.value()).withHeader("Location", REDIRECT_TARGET)));
    server.stubFor(any(urlEqualTo(REDIRECT_TARGET)).willReturn(okJson(objectMapper.writeValueAsString(elsewhere))));
  }

  // The requests that reached the target of stubSendCoinsRedirecting.
  public int redirectTargetRequests() {
    return server.findAll(anyRequestedFor(urlEqualTo(REDIRECT_TARGET))).size();
  }

  // A slow send, so that two deliveries of one request overlap while BitGo answers.
  public void stubSendCoinsAfter(SendCoinsCall call, BitGoSendCoinsResponse response, Duration delay) {
    server.stubFor(sendCoins.requestMatcher(call)
      .willReturn(okJson(objectMapper.writeValueAsString(response)).withFixedDelay((int) delay.toMillis())));
  }

  // The sequenceId of each send asked of the wallet, in order.
  public List<String> sequenceIdsSent(String coin, String walletId) {
    return sendCoinsBodies(coin, walletId).stream()
      .map(body -> objectMapper.readTree(body).path("sequenceId").asString())
      .toList();
  }

  // The sequenceId of each look-up of a send, in order.
  public List<String> sequenceIdsLookedUp() {
    return server.findAll(getRequestedFor(urlMatching("/api/v2/.*/transfer/sequenceId/.*"))).stream()
      .map(request -> request.getUrl().substring(request.getUrl().lastIndexOf('/') + 1))
      .toList();
  }

  public List<String> sendCoinsBodies(String coin, String walletId) {
    return server.findAll(postRequestedFor(urlEqualTo(SendCoinsStubDefinition.path(coin, walletId)))).stream()
      .map(request -> request.getBodyAsString())
      .toList();
  }

  public int sendCoinsRequests() {
    return server.findAll(postRequestedFor(urlMatching("/api/v2/.*/sendcoins"))).size();
  }

  public void stubTransferBySequenceId(SequenceIdCall call, BitGoTransferResponse transfer) {
    getBySequenceId.respondsWith(call, transfer);
  }

  public void stubTransferBySequenceId(SequenceIdCall call, HttpStatus status) {
    getBySequenceId.respondsWith(call, status, Map.of("error", "transfer not found", "name", "NotFound"));
  }

  public int transferBySequenceIdRequests() {
    return server.findAll(getRequestedFor(urlMatching("/api/v2/.*/transfer/sequenceId/.*"))).size();
  }

  public void stubFeeEstimate(String coin, BitGoFeeEstimateResponse response) {
    feeEstimate.respondsWith(coin, response);
  }

  public void stubFeeEstimate(String coin, HttpStatus status) {
    feeEstimate.respondsWith(coin, status, Map.of("error", "unsupported coin", "name", "Invalid"));
  }

  public void stubFeeEstimateAnswering(String coin, String body) {
    server.stubFor(feeEstimate.requestMatcher(coin).willReturn(okJson(body)));
  }

  public void stubFeeEstimateConnectionReset(String coin) {
    server.stubFor(feeEstimate.requestMatcher(coin).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public void stubListWebhooksConnectionReset(WebhooksCall call) {
    server.stubFor(listWebhooks.requestMatcher(call).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public void stubAddWebhook(AddWebhookCall call) {
    addWebhook.respondsWith(call, ourWebhook(call.numConfirmations(), call.allToken()));
  }

  public void stubAddWebhook(AddWebhookCall call, HttpStatus status) {
    addWebhook.respondsWith(call, status, Map.of("error", "invalid webhook", "name", "Invalid"));
  }

  public void stubAddWebhookAnswering(AddWebhookCall call, HttpStatus status, String body) {
    server.stubFor(addWebhook.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  // Every webhook the wallet needs can be added, each matched by its body.
  public void stubAddingTheNeededWebhooks() {
    stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 0, false));
    stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    stubAddWebhook(new AddWebhookCall(ETH_WEBHOOKS, 0, true));
    stubAddWebhook(new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    stubAddWebhook(new AddWebhookCall(BTC_HOLDING_WEBHOOKS, 0, false));
    stubAddWebhook(new AddWebhookCall(ETH_HOLDING_WEBHOOKS, 0, true));
  }

  // Each holding wallet lists the one webhook it needs, at first sight.
  public void stubHoldingWalletsWithTheirWebhooks() {
    stubListWebhooks(BTC_HOLDING_WEBHOOKS, List.of(ourWebhook(0, false)));
    stubListWebhooks(ETH_HOLDING_WEBHOOKS, List.of(ourWebhook(0, true)));
  }

  // The webhooks added to the wallet, in order. Only a body naming our route, the transfer type and
  // our label matches a stub from stubAddWebhook, so those are not repeated here.
  public List<AddWebhookCall> addedWebhooks(WebhooksCall call) {
    return server.findAll(postRequestedFor(urlEqualTo(ListWebhooksStubDefinition.path(call)))).stream()
      .map(request -> objectMapper.readValue(request.getBodyAsString(), BitGoAddWebhookRequest.class))
      .map(request -> new AddWebhookCall(call, request.numConfirmations(), request.allToken()))
      .toList();
  }

  public int listWebhooksRequests(WebhooksCall call) {
    return server.findAll(getRequestedFor(urlPathEqualTo(ListWebhooksStubDefinition.path(call)))).size();
  }

  public void stubRemoveWebhook(RemoveWebhookCall call) {
    removeWebhook.respondsWith(call, Map.of("removed", 1));
  }

  public void stubRemoveWebhook(RemoveWebhookCall call, HttpStatus status) {
    removeWebhook.respondsWith(call, status, Map.of("error", "webhook not found", "name", "Invalid"));
  }

  public void stubRemoveWebhookAnswering(RemoveWebhookCall call, HttpStatus status, String body) {
    server.stubFor(removeWebhook.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  // The ids of the webhooks removed from the wallet, in order.
  public List<String> removedWebhooks(WebhooksCall call) {
    return server.findAll(deleteRequestedFor(urlEqualTo(ListWebhooksStubDefinition.path(call)))).stream()
      .map(request -> objectMapper.readTree(request.getBodyAsString()).get("id").asString())
      .toList();
  }

  // A transfer as BitGo's get-transfer route reports it; each entry is (address, wallet, value
  // in base units), and wallet is null for an address of a wallet that is not ours.
  public static BitGoTransferResponse transfer(String coin, String walletId, String transferId, String txid,
    int confirmations, String state, String type, List<BitGoTransferResponse.Entry> entries) {
    return new BitGoTransferResponse(transferId, coin, walletId, txid, confirmations, state, type, null, entries,
      null, null, null, null);
  }

  public static final String SENDER = "0x0000000000000000000000000000000000000001";

  // 0.5 ETH from SENDER into the address of our Ethereum wallet, as one transfer reports it.
  public static BitGoTransferResponse ethDeposit(String address, int confirmations, String state) {
    return transfer(ETH_COIN, ETH_WALLET_ID, "59cd72485007a239fb00282ed480da1f",
      "0x8a3d7a0e5e0c2b8f4c1d9e6b7a5f3c2d1e0f9a8b7c6d5e4f3a2b1c0d9e8f7a6b", confirmations, state, RECEIVE,
      List.of(entry(SENDER, null, "-500000000000000000"), entry(address, ETH_WALLET_ID, "500000000000000000")));
  }

  public static BitGoTransferResponse.Entry entry(String address, @Nullable String walletId, String valueString) {
    return new BitGoTransferResponse.Entry(address, walletId, valueString);
  }

  public void stubGetTransfer(GetTransferCall call, BitGoTransferResponse transfer) {
    getTransfer.respondsWith(call, transfer);
  }

  // Each call answers the next report, as BitGo's does while the transfer gains confirmations.
  public void stubGetTransferReports(GetTransferCall call, List<BitGoTransferResponse> reports) {
    var scenario = "reports of " + call;
    for (int i = 0; i < reports.size(); i++) {
      var state = i == 0 ? STARTED : "reported " + i;
      var mapping = getTransfer.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willReturn(okJson(objectMapper.writeValueAsString(reports.get(i))));
      server.stubFor(i == reports.size() - 1 ? mapping : mapping.willSetStateTo("reported " + (i + 1)));
    }
  }

  public void stubGetTransfer(GetTransferCall call, HttpStatus status) {
    getTransfer.respondsWith(call, status, Map.of("error", "transfer not found", "name", "InvalidTransferId"));
  }

  public void stubGetTransferAnswering(GetTransferCall call, HttpStatus status, String body) {
    server.stubFor(getTransfer.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  // Feign makes any answer with Retry-After a RetryableException, whatever its status.
  public void stubGetTransferRefusingWithRetryAfter(GetTransferCall call, HttpStatus status) {
    server.stubFor(getTransfer.requestMatcher(call)
      .willReturn(aResponse().withStatus(status.value()).withHeader("Retry-After", "1")
        .withHeader("Content-Type", "application/json").withBody("{\"error\":\"unauthorized\"}")));
  }

  public void stubGetTransferConnectionReset(GetTransferCall call) {
    server.stubFor(getTransfer.requestMatcher(call).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public void stubGetTransferAfter(GetTransferCall call, BitGoTransferResponse transfer, Duration delay) {
    server.stubFor(getTransfer.requestMatcher(call)
      .willReturn(okJson(objectMapper.writeValueAsString(transfer)).withFixedDelay((int) delay.toMillis())));
  }

  public int getTransferRequests() {
    return server.findAll(getRequestedFor(urlMatching("/api/v2/.*/transfer/.*"))).size();
  }

  public void stubCreateAddress(CreateAddressCall call, String address) {
    createAddress.respondsWith(call, new BitGoAddressResponse(address));
  }

  // Each call to the wallet answers the next address, as BitGo issues a new one each time.
  public void stubCreateAddresses(CreateAddressCall call, List<String> addresses) {
    var scenario = "addresses of " + call;
    for (int i = 0; i < addresses.size(); i++) {
      var state = i == 0 ? STARTED : "issued " + i;
      server.stubFor(createAddress.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willSetStateTo("issued " + (i + 1))
        .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(addresses.get(i))))));
    }
  }

  // A slow BitGo, so that concurrent requests overlap while it answers.
  public void stubCreateAddressAfter(CreateAddressCall call, String address, Duration delay) {
    server.stubFor(createAddress.requestMatcher(call)
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(address)))
        .withFixedDelay((int) delay.toMillis())));
  }

  // BitGo fails the first calls with the status, then issues the address.
  public void stubCreateAddressFailingThen(CreateAddressCall call, int failures, HttpStatus status, String address) {
    var scenario = "failing " + call;
    for (int i = 0; i < failures; i++) {
      var state = i == 0 ? STARTED : "failed " + i;
      server.stubFor(createAddress.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willSetStateTo("failed " + (i + 1))
        .willReturn(aResponse().withStatus(status.value())));
    }
    server.stubFor(createAddress.requestMatcher(call)
      .inScenario(scenario)
      .whenScenarioStateIs(failures == 0 ? STARTED : "failed " + failures)
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(address)))));
  }

  public void stubCreateAddress(CreateAddressCall call, HttpStatus status) {
    createAddress.respondsWith(call, status, Map.of("error", "wallet not found", "name", "Invalid"));
  }

  public void stubCreateAddressWithoutAddress(CreateAddressCall call) {
    server.stubFor(createAddress.requestMatcher(call).willReturn(okJson("{\"id\": \"x\"}")));
  }

  // A 2xx or 3xx answer whose body is not the answer BitGo documents.
  public void stubCreateAddressAnswering(CreateAddressCall call, HttpStatus status, String body) {
    server.stubFor(createAddress.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubVerifyAddressAnswering(String coin, String address, HttpStatus status, String body) {
    server.stubFor(verifyAddress.requestMatcher(new VerifyAddressCall(coin, address))
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubCreateAddressConnectionReset(CreateAddressCall call) {
    server
      .stubFor(createAddress.requestMatcher(call).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public void stubVerifyAddress(String coin, String address, boolean valid) {
    verifyAddress.respondsWith(new VerifyAddressCall(coin, address), new BitGoVerifyAddressResponse(valid));
  }

  public void stubVerifyAddress(String coin, String address, HttpStatus status) {
    verifyAddress.respondsWith(new VerifyAddressCall(coin, address), status,
      Map.of("message", "upstream failure", "name", "Error"));
  }

  // BitGo fails the first check of the address with 503, then answers it.
  public void stubVerifyAddressFailingOnceThen(String coin, String address, boolean valid) {
    var scenario = "verify " + coin + " " + address;
    var matcher = new VerifyAddressCall(coin, address);
    server.stubFor(verifyAddress.requestMatcher(matcher).inScenario(scenario).whenScenarioStateIs(STARTED)
      .willSetStateTo("failed once").willReturn(aResponse().withStatus(HttpStatus.SERVICE_UNAVAILABLE.value())));
    server.stubFor(verifyAddress.requestMatcher(matcher).inScenario(scenario).whenScenarioStateIs("failed once")
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoVerifyAddressResponse(valid)))));
  }

  // BitGo answers the first check of the address with the given 2xx body, then answers it.
  public void stubVerifyAddressAnsweringOnceThen(String coin, String address, String body, boolean valid) {
    var scenario = "verify answering " + coin + " " + address;
    var matcher = new VerifyAddressCall(coin, address);
    server.stubFor(verifyAddress.requestMatcher(matcher).inScenario(scenario).whenScenarioStateIs(STARTED)
      .willSetStateTo("answered once").willReturn(okJson(body)));
    server.stubFor(verifyAddress.requestMatcher(matcher).inScenario(scenario).whenScenarioStateIs("answered once")
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoVerifyAddressResponse(valid)))));
  }

  public void stubVerifyAddressWithoutAnswer(String coin, String address) {
    server.stubFor(verifyAddress.requestMatcher(new VerifyAddressCall(coin, address)).willReturn(okJson("{}")));
  }

  public int createAddressRequests(CreateAddressCall call) {
    return server.findAll(postRequestedFor(urlEqualTo(CreateAddressStubDefinition.path(call)))).size();
  }

  public int verifyAddressRequests(String coin) {
    return server.findAll(postRequestedFor(urlEqualTo(VerifyAddressStubDefinition.path(coin)))).size();
  }
}
