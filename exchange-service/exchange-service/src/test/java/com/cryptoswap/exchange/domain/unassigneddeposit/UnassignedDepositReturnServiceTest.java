package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.ReturnDestinationRefusedException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.AddressScreening;
import com.cryptoswap.exchange.domain.exchange.AddressValidator;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionCommandHandler;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositReturnServiceTest {

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private AddressValidator addressValidator;
  @Mock
  private NetworkFeeProvider networkFees;
  @Mock
  private AddressScreening addressScreening;
  @Mock
  private UnassignedDepositCommandHandler commandHandler;
  @Mock
  private OperatorActionCommandHandler actionCommandHandler;

  private UnassignedDepositReturnService service;

  @BeforeEach
  void setUp() {
    service = new UnassignedDepositReturnService(deposits, addressValidator, networkFees, addressScreening,
      commandHandler, actionCommandHandler);
  }

  @Test
  void shouldCheckTheAddressEstimateTheFeeAndReturnTheDeposit() {
    // given
    var deposit = depositPostingCompleted();
    var returned = returnTriggered();
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));
    given(addressValidator.validate(Asset.BTC, RETURN_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screenForUnassignedDeposit(referenceOf(deposit), deposit.publicId(), Asset.BTC,
      RETURN_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
    given(networkFees.estimate(Asset.BTC)).willReturn(FEE_ESTIMATE);
    given(commandHandler.requestReturn(deposit.publicId(), SOME_RETURN_ORDER, FEE_ESTIMATE)).willReturn(returned);

    // when
    var actual = service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER);

    // then
    assertThat(actual).isEqualTo(returned);
  }

  @Test
  void shouldAskNoFeeForAToken() {
    // given
    var deposit = depositPostingCompleted(new CryptoAmount(new BigDecimal("25"), Asset.USDC));
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));
    given(addressValidator.validate(Asset.USDC, RETURN_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screenForUnassignedDeposit(referenceOf(deposit), deposit.publicId(), Asset.USDC,
      RETURN_ADDRESS)).willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.requestReturn(deposit.publicId(), SOME_RETURN_ORDER, null)).willReturn(deposit);

    // when
    service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER);

    // then
    then(networkFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerAReplayAsTheDepositIs() {
    // given
    var deposit = returnTriggered();
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));

    // when
    var actual = service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER);

    // then
    assertThat(actual).isEqualTo(deposit);
    then(addressValidator).shouldHaveNoInteractions();
    then(addressScreening).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseADepositNoOneHas() {
    // given
    var publicId = UUID.randomUUID();
    given(deposits.findByPublicId(publicId)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.requestReturn(publicId, SOME_RETURN_ORDER))
      .isInstanceOf(UnassignedDepositNotFoundException.class)
      .hasMessage("No unassigned deposit has the ID " + publicId);
  }

  @Test
  void shouldRefuseADepositThatCannotBeReturnedBeforeCallingCustody() {
    // given
    var deposit = confirmingDeposit();
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));

    // when / then
    assertThatThrownBy(() -> service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER))
      .isInstanceOf(DepositNotReturnableException.class);
    then(addressValidator).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressNotValidForTheAsset() {
    // given
    var deposit = depositPostingCompleted();
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));
    given(addressValidator.validate(Asset.BTC, RETURN_ADDRESS)).willReturn(AddressVerdict.WRONG_FORMAT);

    // when / then
    assertThatThrownBy(() -> service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER))
      .isInstanceOf(InvalidAddressException.class)
      .hasMessage("The return address is not a valid BTC address: it does not have the format of an address on the "
        + "Bitcoin network");
    then(networkFees).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldRefuseADestinationScreeningDoesNotClearAndRecordTheRefusal(ScreeningDecision decision) {
    // given
    var deposit = depositPostingCompleted();
    given(deposits.findByPublicId(deposit.publicId())).willReturn(Optional.of(deposit));
    given(addressValidator.validate(Asset.BTC, RETURN_ADDRESS)).willReturn(AddressVerdict.VALID);
    given(addressScreening.screenForUnassignedDeposit(referenceOf(deposit), deposit.publicId(), Asset.BTC,
      RETURN_ADDRESS)).willReturn(decision);

    // when
    var thrown = catchThrowable(() -> service.requestReturn(deposit.publicId(), SOME_RETURN_ORDER));

    // then
    assertThat(thrown).isInstanceOf(ReturnDestinationRefusedException.class)
      .hasMessage("The return destination cannot be used; give another address or contact support");
    then(actionCommandHandler).should().recordReturnRefused(SOME_RETURN_ORDER.operator(),
      new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString()),
      SOME_RETURN_ORDER.reason());
    then(networkFees).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  private static String referenceOf(UnassignedDeposit deposit) {
    return ScreeningReferences.unassignedDepositReturn(deposit.publicId(), SOME_RETURN_ORDER.idempotencyKey(),
      RETURN_ADDRESS);
  }
}
