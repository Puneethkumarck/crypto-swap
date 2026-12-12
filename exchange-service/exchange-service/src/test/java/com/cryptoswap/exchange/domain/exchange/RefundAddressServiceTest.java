package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.OTHER_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN_LIFETIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefundAddressServiceTest {

  private static final String WRONG_SECRET = "x".repeat(43);
  private static final String GUEST_REFERENCE = ScreeningReferences.refundAddress(SOME_EXCHANGE_ID,
    RefundAddressSource.GUEST, SOME_REFUND_ADDRESS_KEY.value().toString(), SOME_REFUND_ADDRESS);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private AddressValidator addressValidator;
  @Mock
  private AddressScreening addressScreening;
  @Mock
  private ExchangeCommandHandler commandHandler;
  @Mock
  private ActionTokenRepository tokens;

  private RefundAddressService service;

  @BeforeEach
  void createService() {
    service = new RefundAddressService(exchanges, new ActionCredentials(tokens, SOME_ACTION_TOKEN_LIFETIME, SOME_CLOCK),
      addressValidator, addressScreening, commandHandler);
  }

  @Test
  void shouldGiveACheckedRefundAddressWithTheExchangesSecret() {
    // given
    var given = refundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(GUEST_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY))
      .willReturn(given);

    // when
    var actual = service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY);

    // then
    assertThat(actual).isEqualTo(given);
  }

  @Test
  void shouldGiveACheckedRefundAddressWithOneOfTheExchangesActionTokens() {
    // given
    var missing = refundAddressMissingExchange();
    var given = refundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(missing));
    given(tokens.hashesIssuedAfter(missing.id(), SOME_CLOCK.instant().minus(SOME_ACTION_TOKEN_LIFETIME.duration())))
      .willReturn(List.of(OTHER_ACTION_TOKEN.hash(), SOME_ACTION_TOKEN.hash()));
    given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(GUEST_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY))
      .willReturn(given);

    // when
    var actual = service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_TOKEN.value(),
      SOME_REFUND_ADDRESS_KEY);

    // then
    assertThat(actual).isEqualTo(given);
  }

  @Test
  void shouldRefuseAWrongSecretBeforeAnythingElse() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));

    // when / then
    assertThatThrownBy(() -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, WRONG_SECRET, SOME_REFUND_ADDRESS_KEY))
      .isInstanceOf(ActionSecretRefusedException.class)
      .hasMessage("The action secret does not allow acting on Exchange %s".formatted(SOME_EXCHANGE_ID));
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAWrongSecretEvenWhenNoRefundAddressIsWanted() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundingExchange()));

    // when / then
    assertThatThrownBy(() -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, WRONG_SECRET, SOME_REFUND_ADDRESS_KEY))
      .isInstanceOf(ActionSecretRefusedException.class);
    then(addressValidator).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerARetryWithTheSameKeyAndAddressWithTheExchangeAsItIs() {
    // given
    var given = refundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));

    // when
    var actual = service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY);

    // then
    assertThat(actual).isEqualTo(given);
  }

  @Test
  void shouldAskNoOneAndWriteNothingForARetryWithTheSameKeyAndAddress() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

    // when
    service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY);

    // then
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseTheSameKeyWithAnotherAddressWithoutAskingCustodyService() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

    // when / then
    assertThatThrownBy(() -> service.give(SOME_EXCHANGE_ID, OTHER_REFUND_ADDRESS, SOME_ACTION_SECRET,
      SOME_REFUND_ADDRESS_KEY))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(
        SOME_REFUND_ADDRESS_KEY));
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldGiveARefundAddressOnceTheDepositMovedToTheHoldingWallet() {
    // given
    var posted = holdingPostedExchange();
    var given = posted.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
    given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(GUEST_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY))
      .willReturn(given);

    // when
    var actual = service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY);

    // then
    assertThat(actual).isEqualTo(given);
  }

  @Test
  void shouldRefuseAnAddressWhileAFailedMoveWaitsForAnOperator() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMoveTimedOutExchange()));

    // when / then
    assertThatThrownBy(() -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET,
      SOME_REFUND_ADDRESS_KEY)).isInstanceOf(RefundAddressNotWantedException.class);
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseWhenNoRefundAddressIsWantedWithoutAskingCustodyService() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

    // when / then
    assertThatThrownBy(() -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET,
      OTHER_REFUND_ADDRESS_KEY))
      .isInstanceOf(RefundAddressNotWantedException.class)
      .hasMessage("Exchange %s wants no Refund Address".formatted(SOME_EXCHANGE_ID));
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressCustodyServiceJudgesNotValidForTheAssetSent() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, "not-an-address")).willReturn(AddressVerdict.WRONG_FORMAT);

    // when / then
    assertThatThrownBy(
      () -> service.give(SOME_EXCHANGE_ID, "not-an-address", SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY))
      .isInstanceOf(InvalidAddressException.class)
      .hasMessage("The Refund Address is not a valid BTC address: it does not have the format of an address on the "
        + "Bitcoin network");
    then(commandHandler).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldRefuseAnAddressScreeningDoesNotClearAndRecordNothing(ScreeningDecision decision) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(GUEST_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(decision);

    // when
    var thrown = catchThrowable(
      () -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY));

    // then
    assertThat(thrown).isInstanceOf(RefundAddressRefusedException.class)
      .hasMessage("The Refund Address cannot be used for an Exchange; give another address or contact support");
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldNotScreenARetryWithTheSameKeyAndAddress() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

    // when
    service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY);

    // then
    then(addressScreening).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingWhenCustodyServiceCannotAnswer() {
    // given
    var unavailable = DependencyUnavailableException.of("custody-service", 503, new IllegalStateException("down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, SOME_REFUND_ADDRESS)).willThrow(unavailable);

    // when / then
    assertThatThrownBy(
      () -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY))
      .isSameAs(unavailable);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSayWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(
      () -> service.give(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_ACTION_SECRET, SOME_REFUND_ADDRESS_KEY))
      .isInstanceOf(ExchangeNotFoundException.class);
    then(addressValidator).shouldHaveNoInteractions();
  }
}
