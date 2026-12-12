package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.refundScreened;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.operatorRefundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorRefundAddressServiceTest {

  private static final String OPERATOR_REFERENCE = ScreeningReferences.refundAddress(SOME_EXCHANGE_ID,
    RefundAddressSource.OPERATOR, SOME_REFUND_ADDRESS_ORDER.idempotencyKey(),
    SOME_REFUND_ADDRESS_ORDER.refundAddress());

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private AddressValidator addressValidator;
  @Mock
  private AddressScreening addressScreening;
  @Mock
  private ExchangeOperatorCommandHandler commandHandler;

  private OperatorRefundAddressService service;

  @BeforeEach
  void createService() {
    service = new OperatorRefundAddressService(exchanges, addressValidator, addressScreening, commandHandler);
  }

  @Test
  void shouldSetACheckedRefundAddress() {
    // given
    var set = operatorRefundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(OPERATOR_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, OTHER_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER)).willReturn(set);

    // when
    var actual = service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldAnswerAReplayWithTheExchangeAsItIs() {
    // given
    var set = operatorRefundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(set));

    // when
    var actual = service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldAskNoOneAndWriteNothingForAReplay() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(operatorRefundAddressGivenExchange()));

    // when
    service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatTakesNoAddressBeforeAskingCustodyService() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundingExchange()));

    // when / then
    assertThatThrownBy(() -> service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(RefundAddressNotSettableException.class)
      .hasMessage("Exchange %s takes no Refund Address now".formatted(SOME_EXCHANGE_ID));
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSetARefundAddressOnceTheDepositMovedToTheHoldingWallet() {
    // given
    var posted = holdingPostingFailedExchange();
    var set = posted.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(OPERATOR_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, OTHER_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER)).willReturn(set);

    // when
    var actual = service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldSetAnAddressWhileAFailedMoveWaitsForAnOperator() {
    // given
    var stopped = holdingMoveTimedOutExchange();
    var set = stopped.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(OPERATOR_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, OTHER_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER)).willReturn(set);

    // when
    var actual = service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldSetAnotherAddressOnceTheRefundScreeningOfACooldownDepositStopped() {
    // given
    var stopped = refundScreened(withRefundScreeningCooldownDeposit(finishedCoolingExchange()),
      ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);
    var set = stopped.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(OPERATOR_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, OTHER_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER)).willReturn(set);

    // when
    var actual = service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldRefuseAnotherAddressWhileTheRefundAddressOfACooldownDepositIsBeingScreened() {
    // given
    var screening = withRefundScreeningCooldownDeposit(finishedCoolingExchange());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));

    // when / then
    assertThatThrownBy(() -> service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(RefundAddressNotSettableException.class);
    then(addressValidator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressNotValidForTheAssetSent() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.WRONG_FORMAT);

    // when / then
    assertThatThrownBy(() -> service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(InvalidAddressException.class)
      .hasMessage("The Refund Address is not a valid BTC address: it does not have the format of an address on the "
        + "Bitcoin network");
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeNoOneHas() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldRefuseAnAddressScreeningDoesNotClearAndRecordNothing(ScreeningDecision decision) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(addressValidator.validate(Asset.BTC, OTHER_REFUND_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screen(OPERATOR_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, OTHER_REFUND_ADDRESS))
      .willReturn(decision);

    // when
    var thrown = catchThrowable(() -> service.set(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER));

    // then
    assertThat(thrown).isInstanceOf(RefundAddressRefusedException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }
}
