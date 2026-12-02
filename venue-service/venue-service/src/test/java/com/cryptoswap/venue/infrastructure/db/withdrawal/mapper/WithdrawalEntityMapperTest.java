package com.cryptoswap.venue.infrastructure.db.withdrawal.mapper;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.attemptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.completedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.newWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.refusedWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class WithdrawalEntityMapperTest {

  private final WithdrawalEntityMapper mapper = Mappers.getMapper(WithdrawalEntityMapper.class);

  static Stream<Withdrawal> withdrawals() {
    return Stream.of(newWithdrawal(), attemptedWithdrawal(), acceptedWithdrawal(), completedWithdrawal(),
      refusedWithdrawal());
  }

  @ParameterizedTest
  @MethodSource("withdrawals")
  void shouldReadBackTheWithdrawalItStored(Withdrawal withdrawal) {
    // given
    var entity = mapper.toEntity(withdrawal);

    // when
    var read = mapper.toDomain(entity);

    // then
    assertThat(read).isEqualTo(withdrawal);
  }

  @ParameterizedTest
  @MethodSource("withdrawals")
  void shouldStoreTheCurrentStatusInItsColumn(Withdrawal withdrawal) {
    // when
    var entity = mapper.toEntity(withdrawal);

    // then
    assertThat(entity.getStatus()).isEqualTo(withdrawal.getCurrentState());
  }
}
