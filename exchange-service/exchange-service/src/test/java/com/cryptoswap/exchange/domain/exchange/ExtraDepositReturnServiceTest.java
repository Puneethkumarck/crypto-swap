package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExtraDepositReturnServiceTest {

  private static final String KEY = "6c1f2a8e-0d4b-4e7a-9b3c-5f8d2e1a7c40";
  private static final String DESTINATION = "0x52908400098527886E0F7030069857D2E4169EE7";
  private static final String REASON = "Guest asked for it back";

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private AddressValidator addressValidator;
  @Mock
  private NetworkFeeProvider networkFees;
  @Mock
  private ExchangeOperatorCommandHandler commandHandler;

  private ExtraDepositReturnService service;

  @BeforeEach
  void createService() {
    service = new ExtraDepositReturnService(exchanges, addressValidator, networkFees, commandHandler,
      SOME_ACTION_CLOCK);
  }

  private static UUID depositIdOf(Exchange exchange) {
    return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
  }

  private static ExtraDepositOrder returnOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, KEY, DESTINATION, REASON, ALICE,
      cryptoAmount("0.001", Asset.ETH), SOME_ACTION_CLOCK.instant().truncatedTo(ChronoUnit.MICROS), false);
  }

  @Test
  void shouldOrderTheReturnWithTheFeeEstimateOnceTheAddressIsValid() {
    // given
    var posted = withPostedExtraDeposit(createdExchange());
    var depositId = depositIdOf(posted);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
    given(addressValidator.validate(Asset.ETH, DESTINATION)).willReturn(AddressVerdict.VALID);
    given(networkFees.estimate(Asset.ETH)).willReturn(cryptoAmount("0.001", Asset.ETH));
    given(commandHandler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId, returnOrder(), ALICE_USER))
      .willReturn(posted);

    // when
    var actual = service.orderReturn(SOME_EXCHANGE_ID, depositId, KEY, DESTINATION, REASON, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(posted);
  }

  @Test
  void shouldAnswerAReplayWithoutReadingTheAddressOrTheFee() {
    // given
    var posted = withPostedExtraDeposit(createdExchange());
    var depositId = depositIdOf(posted);
    var ordered = posted.orderExtraDeposit(depositId, returnOrder(), SOME_DEPOSIT_CLOCK).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));

    // when
    var actual = service.orderReturn(SOME_EXCHANGE_ID, depositId, KEY, DESTINATION, REASON, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(ordered);
    then(addressValidator).shouldHaveNoInteractions();
    then(networkFees).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseARecordNotReturnableBeforeAskingCustody() {
    // given
    var confirming = withConfirmingExtraDeposit(createdExchange());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));

    // when / then
    assertThatThrownBy(() -> service.orderReturn(SOME_EXCHANGE_ID, depositIdOf(confirming), KEY, DESTINATION, REASON,
      ALICE_USER))
      .isInstanceOf(ExtraDepositNotActionableException.class);
    then(addressValidator).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressCustodyRefusesForTheAsset() {
    // given
    var posted = withPostedExtraDeposit(createdExchange());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
    given(addressValidator.validate(Asset.ETH, DESTINATION)).willReturn(AddressVerdict.WRONG_FORMAT);

    // when / then
    assertThatThrownBy(() -> service.orderReturn(SOME_EXCHANGE_ID, depositIdOf(posted), KEY, DESTINATION, REASON,
      ALICE_USER))
      .isInstanceOf(InvalidAddressException.class);
    then(networkFees).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }
}
