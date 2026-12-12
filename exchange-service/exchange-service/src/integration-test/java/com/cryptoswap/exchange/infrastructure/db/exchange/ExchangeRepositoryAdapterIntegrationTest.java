package com.cryptoswap.exchange.infrastructure.db.exchange;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.DRIFTED_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.timedOutApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.refundedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.releasedExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueCooledExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueExpiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownReview;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.refundScreened;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withHeldCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeCreatedAt;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.summaryOf;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retried;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.sweepPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.OTHER_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_RELEASE_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweptExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exchange.CreationRequestRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.StatusFilter;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.fixtures.TransferHashProvider;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final UUID OTHER_EXCHANGE_ID = UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110");
  private static final IdempotencyKey OTHER_KEY = IdempotencyKey.parse("1c2d3e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f");

  private final ExchangeRepository exchanges;
  private final CreationRequestRepository creationRequests;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  ExchangeRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ExchangeRepository exchanges,
    CreationRequestRepository creationRequests, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.exchanges = exchanges;
    this.creationRequests = creationRequests;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearExchanges() {
    jdbcTemplate.update("delete from exchange");
    jdbcTemplate.update("delete from exchange_creation_request");
  }

  @Nested
  class ExchangeTests {

    @Test
    void shouldReadBackTheExchangeItSaved() {
      // given
      var exchange = createdExchange();
      exchanges.save(exchange);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(exchange);
    }

    @Test
    void shouldReadBackADepositSavedOnARecordedExchange() {
      // given
      exchanges.save(createdExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      var confirming = depositSeen(recorded, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast()
        .exchange();
      exchanges.save(confirming);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(confirming);
    }

    @Test
    void shouldReadBackASweepWithItsHashAndFee() {
      // given
      var swept = sweptExchange();
      exchanges.save(swept);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(swept);
    }

    @Test
    void shouldReadBackANumberedSweep() {
      // given
      var numbered = retried(sweepRefusedExchange());
      exchanges.save(numbered);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(numbered);
    }

    @Test
    void shouldStoreTheSweepFeeAsJsonText() {
      // given
      exchanges.save(sweptExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(sweep, '$.networkFee')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.0001");
    }

    @Test
    void shouldReadBackTwoVenueOrdersInTheOrderRequested() {
      // given
      var converting = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
      exchanges.save(converting);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(converting);
    }

    @Test
    void shouldStoreTheVenueOrdersAsJsonWithTheirAmountsAsText() {
      // given
      exchanges.save(secondOrderingExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(venue_orders, '$[0].tradableRemainder')) from exchange where public_id = ?",
        String.class, SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.19");
    }

    @Test
    void shouldReadBackACompletedPayout() {
      // given
      var paid = payoutPostedExchange();
      exchanges.save(paid);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(paid);
    }

    @Test
    void shouldReadBackTheRecoveryOrdersAndTheReturnFromTheVenue() {
      // given
      var returned = returnPostedExchange();
      exchanges.save(returned);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(returned);
    }

    @Test
    void shouldReadBackTheRefusedPostingsAndACarriedOutRecovery() {
      // given
      var retried = retried(sweepPostingRefusedExchange());
      exchanges.save(retried);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(retried);
    }

    @Test
    void shouldReadBackAHeldRefundAddress() {
      // given
      var held = returnAddressHeldExchange();
      exchanges.save(held);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(held);
    }

    @Test
    void shouldStoreTheReturnAsJsonWithItsAmountsAsText() {
      // given
      exchanges.save(returnPostedExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(venue_return, '$.amountReceived')) from exchange where public_id = ?",
        String.class, SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.49998");
    }

    @Test
    void shouldReadBackACooldownDepositMovedToTheHoldingWalletAndCountItAsRefundPending() {
      // given
      var cooling = exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress());
      var moved = withMovedCooldownDeposit(cooling);
      exchanges.save(moved);

      // when
      var actual = exchanges.findByPublicId(cooling.publicId());

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(moved);
      assertThat(jdbcTemplate.queryForObject("select refund_pending_extra_deposits from exchange where public_id = ?",
        Integer.class, cooling.publicId().toString())).isEqualTo(1);
    }

    @Test
    void shouldReadBackTheRefundScreeningOfACooldownDeposit() {
      // given
      var cooling = exchanges.save(uniqueCooledExchange());
      var stopped = refundScreened(withRefundScreeningCooldownDeposit(cooling), ScreeningDecision.REFUSE,
        RefundFeeQuote.NOT_READ);
      exchanges.save(stopped);

      // when
      var actual = exchanges.findByPublicId(cooling.publicId());

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(stopped);
      assertThat(actual.orElseThrow().requireExtraDeposit(EXTRA_TRANSFER_ID).refundScreening())
        .isEqualTo(stopped.requireExtraDeposit(EXTRA_TRANSFER_ID).refundScreening()).isNotNull();
    }

    @Test
    void shouldReadBackACooldownDepositKeepingTheAddressOutsideTheOverlay() {
      // given
      var cooling = exchanges.save(uniqueCooledExchange());
      var screening = withScreeningCooldownDeposit(cooling);
      exchanges.save(screening);

      // when
      var actual = exchanges.findByPublicId(cooling.publicId());

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(screening);
      assertThat(jdbcTemplate.queryForObject(
        "select d.kind from exchange_extra_deposit d join exchange e on e.id = d.exchange_id where e.public_id = ?",
        String.class, cooling.publicId().toString())).isEqualTo("COOLDOWN");
      assertThat(jdbcTemplate.queryForObject("select open_extra_deposits from exchange where public_id = ?",
        Integer.class, cooling.publicId().toString())).isZero();
    }

    @Test
    void shouldReadBackAnExtraDepositAndTheCandidates() {
      // given
      exchanges.save(createdExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      var opened = depositSeen(recorded, wrongAssetSeen(3), REQUIRED_CONFIRMATIONS).getLast().exchange();
      var confirming = depositSeen(opened, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
      var withCandidate = depositSeen(confirming, new SeenDeposit("candidate-transfer", SOME_TRANSACTION_HASH,
        cryptoAmount("0.12345678", Asset.BTC), 1), REQUIRED_CONFIRMATIONS).getLast().exchange();
      exchanges.save(withCandidate);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(withCandidate);
      assertThat(jdbcTemplate.queryForObject("select open_extra_deposits from exchange", Integer.class)).isEqualTo(1);
    }

    @Test
    void shouldRaiseTheExchangesVersionForAChangeToAnExtraDepositAlone() {
      // given
      exchanges.save(createdExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      var opened = exchanges.save(depositSeen(recorded, wrongAssetSeen(3), REQUIRED_CONFIRMATIONS).getLast()
        .exchange());
      var raised = depositSeen(opened, wrongAssetSeen(5), REQUIRED_CONFIRMATIONS).getLast().exchange();

      // when
      var actual = exchanges.save(raised);

      // then
      assertThat(actual.version()).isEqualTo(Objects.requireNonNull(opened.version()) + 1);
      assertThat(actual.requireExtraDeposit(EXTRA_TRANSFER_ID).confirmations()).isEqualTo(5);
    }

    @Test
    void shouldRefuseAStaleChangeToAnExtraDepositAlone() {
      // given
      exchanges.save(createdExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      var opened = exchanges.save(depositSeen(recorded, wrongAssetSeen(3), REQUIRED_CONFIRMATIONS).getLast()
        .exchange());
      exchanges.save(depositSeen(opened, wrongAssetSeen(5), REQUIRED_CONFIRMATIONS).getLast().exchange());
      var stale = depositSeen(opened, wrongAssetSeen(4), REQUIRED_CONFIRMATIONS).getLast().exchange();

      // when / then
      assertThatThrownBy(() -> exchanges.save(stale)).isInstanceOf(ConcurrentChangeException.class);
    }

    @Test
    void shouldRefuseAChangeToAVersionGoneStale() {
      // given
      exchanges.save(refundAddressMissingExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      exchanges.save(recorded.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange());
      var stale = recorded.giveRefundAddress(OTHER_REFUND_ADDRESS, OTHER_REFUND_ADDRESS_KEY).exchange();

      // when / then
      assertThatThrownBy(() -> exchanges.save(stale))
        .isInstanceOf(ConcurrentChangeException.class)
        .hasMessage("The Exchange %s was changed at the same moment; send the change again"
          .formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldReadBackTheRefundAddressGivenInRefundPendingAndItsKey() {
      // given
      var given = refundAddressGivenExchange();
      exchanges.save(given);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(given);
    }

    @Test
    void shouldReadBackTheOperatorsRefundAddressOrders() {
      // given
      var given = createdExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange()
        .setRefundAddress(OTHER_REFUND_ADDRESS_ORDER).exchange();
      exchanges.save(given);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(given);
    }

    @Test
    void shouldStoreNoOperatorOrdersAsNull() {
      // given
      exchanges.save(createdExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select refund_address_orders is null from exchange where public_id = ?", Boolean.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isTrue();
    }

    @ParameterizedTest
    @MethodSource("approvals")
    void shouldReadBackTheApprovalWithTheFreshEstimateAndTheAnswer(Exchange given) {
      // given
      exchanges.save(given);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(given);
    }

    static Stream<Exchange> approvals() {
      var microseconds = Clock.fixed(Instant.parse("2026-12-04T10:28:07.946765Z"), ZoneOffset.UTC);
      return Stream.of(awaitingApprovalExchange(), approvedExchange(), timedOutApprovalExchange(),
        unapprovedRefundingExchange(),
        screenedExchange().awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, microseconds).exchange());
    }

    @ParameterizedTest
    @MethodSource("reviews")
    void shouldReadBackTheReviewDecision(Exchange given) {
      // given
      exchanges.save(given);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(given);
    }

    static Stream<Exchange> reviews() {
      var microseconds = Clock.fixed(Instant.parse("2026-12-08T10:28:07.946765Z"), ZoneOffset.UTC);
      return Stream.of(reviewReleasedExchange(), reviewRefusedExchange(),
        heldExchange().decideReview(SOME_RELEASE_ORDER, microseconds).exchange());
    }

    @ParameterizedTest
    @MethodSource("cooldowns")
    void shouldReadBackTheDepositAddressCooldownAsItWasSettled(Exchange given) {
      // given
      exchanges.save(given);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(given);
    }

    @Test
    void shouldReadBackTheReviewOfAHeldCooldownDepositAndCountItUnderTheOverlay() {
      // given
      var microseconds = Clock.fixed(Instant.parse("2026-12-04T10:28:07.946765Z"), ZoneOffset.UTC);
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var kept = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        cooldownReview(CooldownReviewAction.Kind.KEEP, "cooldown-keep", cooldownScreeningReference(held), false,
          microseconds),
        microseconds)).getLast().exchange();
      var reported = new ExchangeStateUpdater().apply(kept, kept.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        new CooldownReviewAction(CooldownReviewAction.Kind.REPORT, "cooldown-report", "SAR filed", "ops-alice", null,
          false, Instant.parse("2026-12-03T09:00:00.123457Z"), microseconds.instant()),
        microseconds))
        .getLast().exchange();
      exchanges.save(reported);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(reported);
      assertThat(jdbcTemplate.queryForObject("select open_extra_deposits from exchange where public_id = ?",
        Integer.class, SOME_EXCHANGE_ID.toString())).isEqualTo(1);
    }

    static Stream<Exchange> cooldowns() {
      var microseconds = Clock.fixed(Instant.parse("2026-12-04T10:28:07.946765Z"), ZoneOffset.UTC);
      return Stream.of(finishedCoolingExchange(), refundedCoolingExchange(), expiredCoolingExchange(),
        releasedExchange(), addressKeptExchange(),
        payoutPostedExchange().startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, microseconds).exchange());
    }

    @Test
    void shouldReadBackTheMoveToTheHoldingWallet() {
      // given
      var posted = holdingPostedExchange();
      exchanges.save(posted);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(posted);
    }

    @Test
    void shouldReadBackAHeldAddressAndEveryDecisionOnItInOrder() {
      // given
      var decided = holdingRefusedExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY)
        .exchange().decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      exchanges.save(decided);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(decided);
    }

    @Test
    void shouldReadBackAnAddressHeldAfterTheMove() {
      // given
      var held = holdingHeldExchange();
      exchanges.save(held);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(held);
    }

    @Test
    void shouldStoreTheMoveAsJsonWithItsAmountsAsText() {
      // given
      exchanges.save(holdingMovedExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(holding_move, '$.amount')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.4999");
    }

    @Test
    void shouldReadBackACompletedRefundAndItsReason() {
      // given
      var refunded = refundPostedExchange();
      exchanges.save(refunded);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(refunded);
    }

    @Test
    void shouldReadBackTheRefundScreeningAndItsDecision() {
      // given
      var stopped = refundScreeningStoppedExchange();
      exchanges.save(stopped);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(stopped);
    }

    @Test
    void shouldStoreThePayoutAsJsonWithItsAmountsAsText() {
      // given
      exchanges.save(paidOutExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(payout, '$.paidOut')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("8.07430021");
    }

    @Test
    void shouldReadAnExchangeWrittenBeforeVenueOrdersWithNone() {
      // given
      var swept = sweptExchange();
      exchanges.save(swept);
      jdbcTemplate.update("update exchange set venue_orders = null where public_id = ?", SOME_EXCHANGE_ID.toString());

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(swept);
    }

    @Test
    void shouldStoreTheDepositAsJsonWithItsAmountAsText() {
      // given
      exchanges.save(confirmingExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(deposit, '$.amount')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.5");
    }

    @Test
    void shouldFindNoExchangeForAnUnknownId() {
      // when
      var actual = exchanges.findByPublicId(OTHER_EXCHANGE_ID);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefuseASecondExchangeWithTheSameExchangeId() {
      // given
      exchanges.save(createdExchange());
      var sameId = createdExchange(SOME_EXCHANGE_ID, OTHER_KEY);

      // when / then
      assertThatThrownBy(() -> exchanges.save(sameId))
        .isInstanceOf(ExchangeAlreadyExistsException.class)
        .hasMessage("Exchange %s is already recorded".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseASecondExchangeWithTheSameKey() {
      // given
      exchanges.save(createdExchange());
      var sameKey = createdExchange(OTHER_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);

      // when / then
      assertThatThrownBy(() -> exchanges.save(sameKey))
        .isInstanceOf(ExchangeAlreadyExistsException.class)
        .hasMessage("Exchange %s is already recorded".formatted(OTHER_EXCHANGE_ID));
    }

    @Test
    void shouldKeepOnlyTheHashOfTheActionSecret() {
      // given
      var exchange = createdExchange();
      exchanges.save(exchange);

      // when
      var stored = jdbcTemplate.queryForObject("select action_secret_hash from exchange where public_id = ?",
        String.class, SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo(exchange.actionSecretHash().value());
    }
  }

  @Nested
  class SearchTests {

    private static final Instant FIRST = Instant.parse("2026-12-01T09:00:00.000001Z");
    private static final Instant SECOND = FIRST.plusSeconds(60);
    private static final Instant THIRD = FIRST.plusSeconds(120);
    private static final String DEPOSIT_A = "bc1qdepositaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String DEPOSIT_B = "bc1qdepositbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String DEPOSIT_C = "bc1qdepositcccccccccccccccccccccccccccccccc";
    private static final String RECIPIENT_A = "0xAbCdEf0000000000000000000000000000000001";
    private static final String RECIPIENT_B = "0xAbCdEf0000000000000000000000000000000002";
    private static final String REFUND_A = "bc1qrefundaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String REFUND_B = "bc1qrefundbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";

    private Exchange first;
    private Exchange second;
    private Exchange third;

    @BeforeEach
    void saveThreeExchanges() {
      first = exchanges.save(exchangeCreatedAt(FIRST, DEPOSIT_A, RECIPIENT_A, REFUND_A));
      second = exchanges.save(exchangeCreatedAt(SECOND, DEPOSIT_B, RECIPIENT_B, REFUND_B));
      third = exchanges.save(exchangeCreatedAt(THIRD, DEPOSIT_C, RECIPIENT_B, REFUND_B));
    }

    @Test
    void shouldListEveryExchangeNewestFirst() {
      // when
      var actual = exchanges.search(query(null, null), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(third), summaryOf(second), summaryOf(first)), 0, 20, 3));
    }

    @Test
    void shouldFindAnExchangeByItsExchangeId() {
      // when
      var actual = exchanges.search(new ListExchangesQuery(second.publicId(), null, null, null, 0, 20), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(second)), 0, 20, 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {DEPOSIT_A, RECIPIENT_A, REFUND_A})
    void shouldFindAnExchangeByAnyOfItsAddresses(String address) {
      // when
      var actual = exchanges.search(query(address, null), null);

      // then
      assertThat(actual.items()).extracting(ExchangeSummary::exchangeId).containsExactly(first.publicId());
    }

    @Test
    void shouldFindAnAddressWrittenInAnotherLetterCase() {
      // when
      var actual = exchanges.search(query(RECIPIENT_A.toUpperCase(Locale.ROOT), null), null);

      // then
      assertThat(actual.items()).extracting(ExchangeSummary::exchangeId).containsExactly(first.publicId());
    }

    @Test
    void shouldNotFindPartOfAnAddress() {
      // when
      var actual = exchanges.search(query(DEPOSIT_A.substring(0, 10), null), null);

      // then
      assertThat(actual).isEqualTo(new ExchangeSummaryPage(List.of(), 0, 20, 0));
    }

    @Test
    void shouldFindTheExchangesInTheStagesGiven() {
      // given
      var confirming = withDeposit(second);

      // when
      var actual = exchanges.search(query(null, null),
        new StatusFilter(Set.of(Exchange.Stage.DEPOSIT_CONFIRMING), false));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(confirming)), 0, 20, 1));
    }

    @Test
    void shouldFindAnExchangeWithAnOpenExtraDepositUnderVerifyingOnly() {
      // given
      var overlaid = exchanges.save(depositSeen(second, wrongAssetSeen(0), REQUIRED_CONFIRMATIONS).getLast()
        .exchange());
      var verifyingStages = Arrays.stream(Exchange.Stage.values())
        .filter(stage -> stage.status() == Exchange.Status.VERIFYING).collect(Collectors.toSet());
      var waitingStages = Arrays.stream(Exchange.Stage.values())
        .filter(stage -> stage.status() == Exchange.Status.WAITING).collect(Collectors.toSet());

      // when
      var verifying = exchanges.search(query(null, null), new StatusFilter(verifyingStages, true));
      var waiting = exchanges.search(query(null, null), new StatusFilter(waitingStages, false));

      // then
      assertThat(verifying.items()).extracting(ExchangeSummary::exchangeId).containsExactly(overlaid.publicId());
      assertThat(verifying.items()).extracting(ExchangeSummary::status).containsExactly(Exchange.Status.VERIFYING);
      assertThat(waiting.items()).extracting(ExchangeSummary::exchangeId)
        .containsExactly(third.publicId(), first.publicId());
    }

    @Test
    void shouldFindAnExchangeWithAWaitingCooldownDepositUnderRefundPendingOnly() {
      // given
      var waiting = exchanges.save(withWaitingCooldownDeposit(
        exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
      var refundPendingStages = Arrays.stream(Exchange.Stage.values())
        .filter(stage -> stage.status() == Exchange.Status.REFUND_PENDING).collect(Collectors.toSet());
      var expiredStages = Arrays.stream(Exchange.Stage.values())
        .filter(stage -> stage.status() == Exchange.Status.EXPIRED).collect(Collectors.toSet());

      // when
      var pending = exchanges.search(query(null, null), new StatusFilter(refundPendingStages, false, true));
      var expired = exchanges.search(query(null, null), new StatusFilter(expiredStages, false, false));

      // then
      assertThat(pending.items()).extracting(ExchangeSummary::exchangeId).containsExactly(waiting.publicId());
      assertThat(pending.items()).extracting(ExchangeSummary::status)
        .containsExactly(Exchange.Status.REFUND_PENDING);
      assertThat(expired.items()).extracting(ExchangeSummary::exchangeId).doesNotContain(waiting.publicId());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldFindAnExchangeByItsDepositsTransactionHash(boolean upperCase) {
      // given
      var confirming = withDeposit(second);
      var hash = upperCase ? SOME_TRANSACTION_HASH.toUpperCase(Locale.ROOT) : SOME_TRANSACTION_HASH;

      // when
      var actual = exchanges.search(query(null, hash), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(confirming)), 0, 20, 1));
    }

    @ParameterizedTest
    @ArgumentsSource(TransferHashProvider.class)
    void shouldFindAnExchangeByTheHashOfAnyOfItsTransfers(Supplier<Exchange> transferred, String hash) {
      // given
      var saved = exchanges.save(transferred.get());

      // when
      var actual = exchanges.search(query(null, hash), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(saved)), 0, 20, 1));
    }

    @Test
    void shouldNotFindATransferWithNoHashYet() {
      // given
      exchanges.save(sweepingExchange());

      // when
      var actual = exchanges.search(query(null, "null"), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(List.of(), 0, 20, 0));
    }

    @Test
    void shouldKeepADepositWhoseHashIsLongerThanASearchTakes() {
      // given
      var longHash = "ab".repeat(100);
      var confirming = exchanges.save(depositSeen(second, new SeenDeposit(SOME_TRANSFER_ID, longHash,
        cryptoAmount("0.5", Asset.BTC), 1), REQUIRED_CONFIRMATIONS).getLast().exchange());

      // when
      var actual = exchanges.search(query(null, longHash.substring(0, 128)), null);

      // then
      assertThat(actual.items()).extracting(ExchangeSummary::exchangeId).containsExactly(confirming.publicId());
    }

    @Test
    void shouldMatchEveryFilterGiven() {
      // when
      var actual = exchanges.search(query(RECIPIENT_A, null),
        new StatusFilter(Set.of(Exchange.Stage.EXPIRED), false));

      // then
      assertThat(actual).isEqualTo(new ExchangeSummaryPage(List.of(), 0, 20, 0));
    }

    @Test
    void shouldReadOnePageAtATime() {
      // when
      var actual = exchanges.search(new ListExchangesQuery(null, null, null, null, 1, 2), null);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeSummaryPage(
        List.of(summaryOf(first)), 1, 2, 3));
    }

    @Test
    void shouldAnswerThatAnExchangeExists() {
      // when
      var actual = exchanges.existsByPublicId(first.publicId());

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldAnswerThatNoExchangeHasAnUnknownId() {
      // when
      var actual = exchanges.existsByPublicId(OTHER_EXCHANGE_ID);

      // then
      assertThat(actual).isFalse();
    }

    private static ListExchangesQuery query(@Nullable String address, @Nullable String transactionHash) {
      return new ListExchangesQuery(null, null, address, transactionHash, 0, 20);
    }

    private Exchange withDeposit(Exchange waiting) {
      var confirming = depositSeen(waiting, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
      return exchanges.save(confirming);
    }
  }

  @Nested
  class CreationRequestTests {

    @Test
    void shouldBindANewKey() {
      // when
      var actual = creationRequests.bind(SOME_CREATION_REQUEST);

      // then
      assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
    }

    @Test
    void shouldAnswerTheBindingOnRecordForAKeyAlreadyBound() {
      // given
      creationRequests.bind(SOME_CREATION_REQUEST);
      var later = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, "the hash of another request",
        OTHER_EXCHANGE_ID);

      // when
      var actual = creationRequests.bind(later);

      // then
      assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
    }

    @Test
    void shouldBindAnotherKeyApart() {
      // given
      creationRequests.bind(SOME_CREATION_REQUEST);
      var other = new CreationRequest(Channel.WEB, OTHER_KEY, SOME_CREATION_REQUEST.payloadHash(),
        OTHER_EXCHANGE_ID);

      // when
      var actual = creationRequests.bind(other);

      // then
      assertThat(actual).isEqualTo(other);
    }
  }
}
