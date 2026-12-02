package com.cryptoswap.exchange.application.security;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.UNKNOWN_KEY;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.application.config.OpsProperties;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OperatorKeysTest {

  private final OperatorKeys operatorKeys = new OperatorKeys(
    new OpsProperties(List.of(ALICE + ":" + ALICE_KEY_HASH, BOB + ":" + BOB_KEY_HASH)));

  @Test
  void shouldFindTheOperatorOfAKey() {
    // when
    var actual = operatorKeys.operatorOf(BOB_KEY);

    // then
    assertThat(actual).hasValue(new Operator(BOB));
  }

  @Test
  void shouldFindTheFirstOperatorOfTheList() {
    // when
    var actual = operatorKeys.operatorOf(ALICE_KEY);

    // then
    assertThat(actual).hasValue(new Operator(ALICE));
  }

  @ParameterizedTest
  @ValueSource(strings = {UNKNOWN_KEY, "", " owmkXhjpFeDTY0cV6gAWt-1XL3iFkteIZobG1RDDGiE",
    "OWMKXHJPFEDTY0CV6GAWT-1XL3IFKTEIZOBG1RDDGIE", ALICE_KEY_HASH})
  void shouldFindNoOperatorForAnyOtherKey(String key) {
    // when
    var actual = operatorKeys.operatorOf(key);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAdmitNoOneWithoutOperators() {
    // given
    var none = new OperatorKeys(new OpsProperties(List.of()));

    // when
    var actual = none.operatorOf(ALICE_KEY);

    // then
    assertThat(actual).isEmpty();
  }

  // `make operator-key` hashes the base64url text of the key, as printed, to lower-case hex.
  @Test
  void shouldHashAKeyAsTheMakeTargetDoes() {
    // when
    var actual = Sha256.hex(ALICE_KEY);

    // then
    assertThat(actual).isEqualTo(ALICE_KEY_HASH);
  }
}
