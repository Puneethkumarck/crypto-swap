package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING_REQUESTED;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressScreeningRequestedEventHandlerTest {

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private AddressScreeningQueryHandler queryHandler;

  @Mock
  private AddressScreeningCommandHandler commandHandler;

  @InjectMocks
  private AddressScreeningRequestedEventHandler handler;

  @ParameterizedTest
  @EnumSource(ScreeningResult.class)
  void shouldScreenRecordAndPublishARequestWhoseReferenceIsNotOnRecord(ScreeningResult result) {
    // given
    given(queryHandler.findFirstByReference(SOME_SCREENING_REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(result);
    given(commandHandler.recordAndPublish(SOME_ADDRESS_SCREENING_REQUESTED, result))
      .willReturn(addressScreeningBuilder().result(result).build());

    // when
    handler.handle(SOME_ADDRESS_SCREENING_REQUESTED);

    // then
    then(commandHandler).should().recordAndPublish(SOME_ADDRESS_SCREENING_REQUESTED, result);
  }

  @ParameterizedTest
  @EnumSource(ScreeningResult.class)
  void shouldNeitherScreenNorPublishAReferenceOnRecordWhateverItsResult(ScreeningResult result) {
    // given
    given(queryHandler.findFirstByReference(SOME_SCREENING_REFERENCE))
      .willReturn(Optional.of(addressScreeningBuilder().result(result).build()));

    // when
    handler.handle(SOME_ADDRESS_SCREENING_REQUESTED);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  static Stream<AddressScreening> otherScreenings() {
    return Stream.of(
      addressScreeningBuilder().exchangeId(UUID.randomUUID()).build(),
      addressScreeningBuilder().asset(Asset.USDC).build(),
      addressScreeningBuilder().address(SOME_ETH_ADDRESS.toUpperCase(Locale.ROOT)).build());
  }

  @ParameterizedTest
  @MethodSource("otherScreenings")
  void shouldRefuseAReferenceOnRecordForAnotherAddress(AddressScreening onRecord) {
    // given
    given(queryHandler.findFirstByReference(SOME_SCREENING_REFERENCE)).willReturn(Optional.of(onRecord));

    // when / then
    assertThatThrownBy(() -> handler.handle(SOME_ADDRESS_SCREENING_REQUESTED))
      .isInstanceOf(ReusedScreeningReferenceException.class);
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldScreenOnceWhenTheSameRequestIsHandledTwice() {
    // given
    var result = ScreeningResult.CLEAR;
    given(queryHandler.findFirstByReference(SOME_SCREENING_REFERENCE)).willReturn(Optional.empty())
      .willReturn(Optional.of(addressScreeningBuilder().result(result).build()));
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(result);
    given(commandHandler.recordAndPublish(SOME_ADDRESS_SCREENING_REQUESTED, result))
      .willReturn(addressScreeningBuilder().result(result).build());
    handler.handle(SOME_ADDRESS_SCREENING_REQUESTED);

    // when
    handler.handle(SOME_ADDRESS_SCREENING_REQUESTED);

    // then
    then(screeningProvider).should().screenAddress(Asset.USDT, SOME_ETH_ADDRESS);
    then(commandHandler).should().recordAndPublish(SOME_ADDRESS_SCREENING_REQUESTED, result);
  }
}
