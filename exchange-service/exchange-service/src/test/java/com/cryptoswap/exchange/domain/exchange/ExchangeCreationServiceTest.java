package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_CLIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.CREATE_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.creationlimit.CreationLimiter;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseQueryHandler;
import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.CreationPausedException;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RecipientAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exchange.model.CreationOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCreationServiceTest {

  private static final CreationRequest CANDIDATE = SOME_CREATION_REQUEST;

  @Mock
  private CreationRequestRepository creationRequests;
  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private Estimator estimator;
  @Mock
  private AddressValidator addressValidator;
  @Mock
  private AddressScreening addressScreening;
  @Mock
  private DepositAddressProvider depositAddresses;
  @Mock
  private ExchangeCommandHandler commandHandler;
  @Mock
  private CreationPauseQueryHandler creationPauses;
  @Mock
  private CreationLimiter creationLimiter;
  @Captor
  private ArgumentCaptor<CreationRequest> candidate;
  @Captor
  private ArgumentCaptor<NewExchange> newExchange;

  @InjectMocks
  private ExchangeCreationService service;

  static Stream<RuntimeException> limitRefusals() {
    return Stream.of(CreationRateLimitedException.tooManyAttempts(), TooManyOpenExchangesException.waitingForDeposit());
  }

  @Nested
  class WhenTheKeyIsNew {

    @BeforeEach
    void bindTheKey() {
      given(creationRequests.bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId")))
        .willReturn(SOME_CREATION_REQUEST);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    }

    @Test
    void shouldCreateTheExchangeOnceEveryCheckPassed() {
      // given
      var exchange = createdExchange();
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(exchange);

      // when
      var actual = service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(CreationOutcome.created(exchange));
    }

    @Test
    void shouldCheckEverythingBeforeTakingTheDepositAddress() {
      // given
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(createdExchange());

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      var order = inOrder(creationRequests, estimator, addressValidator, addressScreening, depositAddresses,
        commandHandler);
      then(creationRequests).should(order).bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId"));
      then(estimator).should(order).estimate(BTC_ETH, CREATE_EXCHANGE.entered());
      then(addressValidator).should(order).validate(Asset.ETH, SOME_RECIPIENT_ADDRESS);
      then(addressValidator).should(order).validate(Asset.BTC, SOME_REFUND_ADDRESS);
      then(addressScreening).should(order).screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID),
        SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS);
      then(addressScreening).should(order).screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID),
        SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);
      then(depositAddresses).should(order).assign(SOME_EXCHANGE_ID, Asset.BTC);
      then(commandHandler).should(order).create(NEW_EXCHANGE);
    }

    @Test
    void shouldBindTheKeyToARandomExchangeId() {
      // given
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(createdExchange());

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      then(creationRequests).should().bind(candidate.capture());
      assertThat(candidate.getValue().exchangeId().version()).isEqualTo(4);
    }

    @Test
    void shouldRefuseAnInvalidRecipientAddressBeforeScreening() {
      // given
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.WRONG_FORMAT);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isInstanceOf(InvalidAddressException.class)
        .hasMessage("The Recipient Address is not a valid ETH address: it does not have the format of an "
          + "address on the Ethereum network");
      then(addressScreening).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnInvalidRefundAddress() {
      // given
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS))
        .willReturn(AddressVerdict.NOT_VALID_ON_NETWORK);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isInstanceOf(InvalidAddressException.class)
        .hasMessage("The Refund Address is not a valid BTC address: it fails the Bitcoin network's check, which "
          + "is often a typing mistake");
      then(addressScreening).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldRefuseARefundAddressScreeningDoesNotLetProceedBeforeScreeningTheRecipient(
      ScreeningDecision decision) {
      // given
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
        Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(decision);

      // when
      var thrown = catchThrowable(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS));

      // then
      assertThat(thrown).isInstanceOf(RefundAddressRefusedException.class)
        .hasMessage("The Refund Address cannot be used for an Exchange; give another address or contact support");
      then(addressScreening).should(never()).screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID),
        SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldRefuseARecipientAddressScreeningDoesNotLetProceed(ScreeningDecision decision) {
      // given
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
        Asset.BTC,
        SOME_REFUND_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
      given(addressScreening.screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID, Asset.ETH,
        SOME_RECIPIENT_ADDRESS)).willReturn(decision);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isInstanceOf(RecipientAddressRefusedException.class)
        .hasMessage("The Recipient Address cannot be used for an Exchange; give another address or contact "
          + "support");
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldCheckNoAddressWhenTheAmountIsRefused() {
      // given
      var refusal = BelowMinimumException.of(BTC_ETH_SEND_ESTIMATE.limits().minimum());
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willThrow(refusal);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isSameAs(refusal);
      then(addressValidator).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAPausedPairBeforeAskingAnyService() {
      // given
      given(creationPauses.isPaused(BTC_ETH)).willReturn(true);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isExactlyInstanceOf(CreationPausedException.class)
        .hasMessage("Creation of new Exchanges is paused for BTC to ETH; try again later");
      then(estimator).shouldHaveNoInteractions();
      then(addressValidator).shouldHaveNoInteractions();
      then(addressScreening).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldAskWhetherThePairIsPausedBeforeTheEstimate() {
      // given
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(createdExchange());

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      var order = inOrder(creationRequests, creationPauses, estimator);
      then(creationRequests).should(order).bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId"));
      then(creationPauses).should(order).isPaused(BTC_ETH);
      then(estimator).should(order).estimate(BTC_ETH, CREATE_EXCHANGE.entered());
    }

    @Test
    void shouldCheckTheLimitsAfterThePauseAndBeforeTheEstimate() {
      // given
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(createdExchange());

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      var order = inOrder(creationPauses, creationLimiter, estimator);
      then(creationPauses).should(order).isPaused(BTC_ETH);
      then(creationLimiter).should(order).admit(SOME_CLIENT_ADDRESS);
      then(estimator).should(order).estimate(BTC_ETH, CREATE_EXCHANGE.entered());
    }

    @Test
    void shouldCountNoAttemptForAPausedPair() {
      // given
      given(creationPauses.isPaused(BTC_ETH)).willReturn(true);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isExactlyInstanceOf(CreationPausedException.class);
      then(creationLimiter).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.ExchangeCreationServiceTest#limitRefusals")
    void shouldRefuseOverALimitBeforeAskingAnyService(RuntimeException refusal) {
      // given
      given(creationLimiter.admit(SOME_CLIENT_ADDRESS)).willThrow(refusal);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS)).isSameAs(refusal);
      then(estimator).shouldHaveNoInteractions();
      then(addressValidator).shouldHaveNoInteractions();
      then(addressScreening).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseWhenNoDepositAddressIsFreeAndCreateNothing() {
      // given
      var poolEmpty = DepositAddressPoolEmptyException.forAsset(Asset.BTC, new IllegalStateException("409"));
      given(creationLimiter.admit(SOME_CLIENT_ADDRESS)).willReturn(SOME_IP_KEY);
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
        Asset.BTC,
        SOME_REFUND_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
      given(addressScreening.screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID, Asset.ETH,
        SOME_RECIPIENT_ADDRESS))
        .willReturn(ScreeningDecision.PROCEED);
      given(depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC)).willThrow(poolEmpty);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS)).isSameAs(poolEmpty)
        .hasMessage("No Deposit Address for BTC is free right now; try again later");
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldGiveTheExchangeTheIpKeyOfItsAddress() {
      // given
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE)).willReturn(createdExchange());

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      then(commandHandler).should().create(newExchange.capture());
      assertThat(newExchange.getValue().creationIpKey()).isEqualTo(SOME_IP_KEY);
    }

    @Test
    void shouldAnswerTheExchangeAConcurrentCreationRecordedFirst() {
      // given
      var exchange = createdExchange();
      givenEveryCheckPasses();
      given(commandHandler.create(NEW_EXCHANGE))
        .willThrow(ExchangeAlreadyExistsException.of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate")));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(exchange));

      // when
      var actual = service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(CreationOutcome.replayed(exchange));
    }

    private void givenEveryCheckPasses() {
      given(creationLimiter.admit(SOME_CLIENT_ADDRESS)).willReturn(SOME_IP_KEY);
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
        Asset.BTC,
        SOME_REFUND_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
      given(addressScreening.screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID, Asset.ETH,
        SOME_RECIPIENT_ADDRESS))
        .willReturn(ScreeningDecision.PROCEED);
      given(depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC)).willReturn(SOME_DEPOSIT_ADDRESS);
    }
  }

  @Nested
  class WhenTheKeyIsBound {

    @Test
    void shouldAnswerTheRecordedExchangeAndAskNothing() {
      // given
      var exchange = createdExchange();
      given(creationRequests.bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId")))
        .willReturn(SOME_CREATION_REQUEST);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

      // when
      var actual = service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(CreationOutcome.replayed(exchange));
      then(creationPauses).shouldHaveNoInteractions();
      then(creationLimiter).shouldHaveNoInteractions();
      then(estimator).shouldHaveNoInteractions();
      then(addressValidator).shouldHaveNoInteractions();
      then(addressScreening).shouldHaveNoInteractions();
      then(depositAddresses).shouldHaveNoInteractions();
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldCreateUnderTheBoundExchangeIdWhenAnEarlierTryFailed() {
      // given
      var earlierId = UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110");
      var earlier = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, CREATE_EXCHANGE.payloadHash(), earlierId);
      given(creationRequests.bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId"))).willReturn(earlier);
      given(exchanges.findByPublicId(earlierId)).willReturn(Optional.empty());
      given(creationLimiter.admit(SOME_CLIENT_ADDRESS)).willReturn(SOME_IP_KEY);
      given(estimator.estimate(BTC_ETH, CREATE_EXCHANGE.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.refundAddressAtCreation(earlierId), earlierId, Asset.BTC,
        SOME_REFUND_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
      given(addressScreening.screen(ScreeningReferences.recipientAddress(earlierId), earlierId, Asset.ETH,
        SOME_RECIPIENT_ADDRESS))
        .willReturn(ScreeningDecision.PROCEED);
      given(depositAddresses.assign(earlierId, Asset.BTC)).willReturn(SOME_DEPOSIT_ADDRESS);
      var created = new NewExchange(earlierId, CREATE_EXCHANGE, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS,
        SOME_IP_KEY);
      given(commandHandler.create(created)).willReturn(createdExchange(earlierId));

      // when
      service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS);

      // then
      then(depositAddresses).should().assign(earlierId, Asset.BTC);
    }

    @Test
    void shouldRefuseTheKeyForAnotherRequest() {
      // given
      var other = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, "the hash of another request",
        SOME_EXCHANGE_ID);
      given(creationRequests.bind(argThatIsEqualIgnoringTimestampsAnd(CANDIDATE, "exchangeId"))).willReturn(other);

      // when / then
      assertThatThrownBy(() -> service.create(CREATE_EXCHANGE, SOME_CLIENT_ADDRESS))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(SOME_IDEMPOTENCY_KEY));
      then(exchanges).shouldHaveNoInteractions();
      then(estimator).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenNoRefundAddressIsGiven {

    @Test
    void shouldNotValidateARefundAddressThatWasNotGiven() {
      // given
      var request = createExchangeBuilder().refundAddress(null).build();
      var withoutRefund = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, request.payloadHash(),
        SOME_EXCHANGE_ID);
      given(creationRequests.bind(argThatIsEqualIgnoringTimestampsAnd(withoutRefund, "exchangeId")))
        .willReturn(withoutRefund);
      given(creationLimiter.admit(SOME_CLIENT_ADDRESS)).willReturn(SOME_IP_KEY);
      given(estimator.estimate(BTC_ETH, request.entered())).willReturn(BTC_ETH_SEND_ESTIMATE);
      given(addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS)).willReturn(AddressVerdict.VALID);
      given(addressScreening.screen(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID, Asset.ETH,
        SOME_RECIPIENT_ADDRESS))
        .willReturn(ScreeningDecision.PROCEED);
      given(depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC)).willReturn(SOME_DEPOSIT_ADDRESS);
      var created = new NewExchange(SOME_EXCHANGE_ID, request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS,
        SOME_IP_KEY);
      given(commandHandler.create(created)).willReturn(createdExchange());

      // when
      service.create(request, SOME_CLIENT_ADDRESS);

      // then
      then(addressValidator).should(never()).validate(Asset.BTC, SOME_REFUND_ADDRESS);
      then(addressScreening).should(never()).screen(ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID),
        SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS);
    }
  }
}
