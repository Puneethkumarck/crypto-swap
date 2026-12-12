package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressScreeningQueryHandlerTest {

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  @InjectMocks
  private AddressScreeningQueryHandler handler;

  @Test
  void shouldFindTheFirstSettledEntryOnRecord() {
    // given
    given(complianceRecordRepository.findFirstSettled(SOME_SCREENING_REFERENCE))
      .willReturn(Optional.of(SOME_ADDRESS_SCREENING));

    // when
    var actual = handler.findFirstSettled(SOME_SCREENING_REFERENCE);

    // then
    assertThat(actual).contains(SOME_ADDRESS_SCREENING);
  }

  @Test
  void shouldFindTheFirstEntryOfAReference() {
    // given
    given(complianceRecordRepository.findFirstByReference(SOME_SCREENING_REFERENCE))
      .willReturn(Optional.of(SOME_ADDRESS_SCREENING));

    // when
    var actual = handler.findFirstByReference(SOME_SCREENING_REFERENCE);

    // then
    assertThat(actual).contains(SOME_ADDRESS_SCREENING);
  }
}
