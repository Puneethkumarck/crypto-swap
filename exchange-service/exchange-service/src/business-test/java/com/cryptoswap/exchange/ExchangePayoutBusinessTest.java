package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.exchangingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.finishedStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.sendingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.finishedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.sendingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.completedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.failedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPosting;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingReference;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.withdrawCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPosting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkEmail;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

// The converted proceeds are paid out to the Recipient Address (#28): exchange-service asks venue-service to withdraw
// the net proceeds less the Margin, shows the Guest the hash and the amount received once the Venue confirmed it, and
// records the payout in the Ledger. The deposit's 0.5 BTC sells in full for 8.1234 ETH with a Venue fee of 0.0081234
// ETH: 8.1152766 ETH, times one less the Margin of 0.005, rounded down to 8 decimals, is 8.07470021 ETH. The Venue
// takes a fee of 0.0004 ETH from it. The payout Posting withholds that fee and the Venue fee from the Guest, so the
// Margin is 8.1234 less 8.07430021, 0.0004 and 0.0081234: 0.04057639 ETH (#126). Once the payout is recorded, the
// Deposit Address is kept through the profile's cooldown of a few seconds and then released (#33). The test plays
// venue-service and ledger-service on their topics, and reads custody-service's release topic.
class ExchangePayoutBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach its topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic watchTopic;
  private KafkaTestTopic orderTopic;
  private KafkaTestTopic withdrawTopic;
  private KafkaTestTopic releaseTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangePayoutBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    watchTopic = new KafkaTestTopic(context.kafkaBrokers(), context.watchRequests());
    orderTopic = new KafkaTestTopic(context.kafkaBrokers(), context.orderRequests());
    withdrawTopic = new KafkaTestTopic(context.kafkaBrokers(), context.withdrawRequests());
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    releaseTopic.close();
    withdrawTopic.close();
    orderTopic.close();
    watchTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldPayOutTheProceedsLessTheMarginShowThemAndRecordThePayout() {
    // given
    var created = payoutRequested();

    // when
    helper.publishWithdrawalResult(completedWithdrawal(created.exchangeId(), "8.07470021", "0.0004"));

    // then
    var posting = postingWith(created, payoutPostingReference(created.exchangeId()));
    assertThat(posting).usingRecursiveComparison().isEqualTo(payoutPosting(created.exchangeId(), "8.07430021",
      "0.0004", "0.0081234", "0.04057639"));
    helper.publishPosted(posting);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(finishedExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, SOME_PAYOUT_HASH, "8.07430021"));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH),
        sendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        finishedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // The Finished Exchange keeps its Deposit Address through the cooldown, then asks custody-service to release it,
  // keyed by the Exchange ID, and its Status changes no more (#33).
  @Test
  void shouldReleaseTheDepositAddressOnceTheCooldownEndsWithNoStatusChangeAfterFinished() {
    // given
    var created = payoutRequested();
    helper.publishWithdrawalResult(completedWithdrawal(created.exchangeId(), "8.07470021", "0.0004"));

    // when
    helper.publishPosted(postingWith(created, payoutPostingReference(created.exchangeId())));

    // then
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(release -> objectMapper.readValue(release.value(), ReleaseDepositAddressCommand.class))
      .containsExactly(releaseDepositAddressCommand(created.exchangeId()));
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(finishedExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, SOME_PAYOUT_HASH, "8.07430021"));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH),
        sendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        finishedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // The Guest who gave an email is told the Exchange finished, with what they received and the payout's hash (#41).
  @Test
  void shouldEmailTheGuestWhatTheyReceivedOnceFinished() {
    // given
    var created = payoutRequested();
    helper.publishWithdrawalResult(completedWithdrawal(created.exchangeId(), "8.07470021", "0.0004"));

    // when
    helper.publishPosted(postingWith(created, payoutPostingReference(created.exchangeId())));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(postmark.sentAbout(created.exchangeId()))
      .containsExactly(PostmarkEmail.of(SOME_EMAIL, "Your Exchange is finished", """
        Hello,

        Your Exchange %1$s is finished.

        You received: 8.07430021 ETH
        Transaction: %2$s

        See your Exchange here:
        https://crypto-swap.test/exchanges/%1$s

        We use this email address only for notices about this Exchange.
        """.formatted(created.exchangeId(), SOME_PAYOUT_HASH))));
  }

  @Test
  void shouldAnswerSendingAndDelayedAndPostNothingWhenTheWithdrawalFails() {
    // given
    var created = payoutRequested();

    // when
    helper.publishWithdrawalResult(failedWithdrawal(created.exchangeId(), "8.07470021"));

    // then
    helper.awaitAnswer(sendingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    assertThat(postingTopic.readFor(postingOf(created, payoutPostingReference(created.exchangeId())), QUIET))
      .isEmpty();
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH),
        sendingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // An Exchange whose 0.5 BTC sold in full in one Venue Order, recorded in the Ledger, and whose payout venue-service
  // has received: 8.07470021 ETH to the Recipient Address.
  private ExchangeResponse payoutRequested() {
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishSweepCompleted(created);
    watchTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishCredited(created);
    helper.publishSweepPosted(created);
    orderTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId())
      .sold(amountOf("0.5", com.cryptoswap.venue.api.model.Asset.BTC))
      .unfilled(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .tradableRemainder(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .proceeds(amountOf("8.1234", com.cryptoswap.venue.api.model.Asset.ETH))
      .venueFee(amountOf("0.0081234", com.cryptoswap.venue.api.model.Asset.ETH))
      .build());
    var orderPosting = postingWith(created, venueOrderPostingReference(created.exchangeId(), 1));
    assertThat(orderPosting).usingRecursiveComparison().isEqualTo(venueOrderPosting(created.exchangeId(), 1, List.of(
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.5"), credit(Account.VENUE, Asset.BTC, "0.5"),
      debit(Account.VENUE, Asset.ETH, "8.1234"), credit(Account.OWED_TO_GUESTS, Asset.ETH, "8.1234"),
      debit(Account.VENUE_FEES, Asset.ETH, "0.0081234"), credit(Account.VENUE, Asset.ETH, "0.0081234"))));
    helper.publishPosted(orderPosting);
    assertThat(withdrawTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), WithdrawCommand.class))
      .containsExactly(withdrawCommand(created.exchangeId(), "8.07470021", SOME_RECIPIENT_ADDRESS));
    helper.awaitAnswer(sendingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, false));
    return created;
  }

  private PostingRequestedEvent postingWith(ExchangeResponse created, String reference) {
    return postingTopic.await(postingOf(created, reference), 1, PATIENCE).stream()
      .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .findFirst()
      .orElseThrow();
  }

  private Predicate<ConsumerRecord<String, String>> postingOf(ExchangeResponse created, String reference) {
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }
}
