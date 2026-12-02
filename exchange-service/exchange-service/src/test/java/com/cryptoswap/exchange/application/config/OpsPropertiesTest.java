package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.application.config.OpsProperties.OperatorEntry;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OpsPropertiesTest {

  @Test
  void shouldReadEveryEntry() {
    // given
    var properties = new OpsProperties(List.of(ALICE + ":" + ALICE_KEY_HASH, " " + BOB + ":" + BOB_KEY_HASH + " "));

    // when
    var actual = properties.entries();

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(List.of(new OperatorEntry(ALICE, ALICE_KEY_HASH), new OperatorEntry(BOB, BOB_KEY_HASH)));
  }

  @Test
  void shouldAllowNoOperators() {
    // given
    var properties = new OpsProperties(List.of());

    // when
    var actual = properties.entries();

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "ops-alice                                                                  | is not <name>:<sha256-hex>",
    ":d037e50fb13ba462f32a11acfd64d9f847af5c2bc0e86d416709bde3e6240819          | has a name that is not 1 to 64 letters, digits, '.', '_', '-' or '@'",
    "ops alice:d037e50fb13ba462f32a11acfd64d9f847af5c2bc0e86d416709bde3e6240819 | has a name that is not 1 to 64 letters, digits, '.', '_', '-' or '@'",
    "ops-alice:D037E50FB13BA462F32A11ACFD64D9F847AF5C2BC0E86D416709BDE3E6240819 | has a key hash that is not 64 lower-case hexadecimal characters",
    "ops-alice:d037e50fb13ba462f32a11acfd64d9f847af5c2bc0e86d416709bde3e624081  | has a key hash that is not 64 lower-case hexadecimal characters",
    "ops-alice:                                                                 | has a key hash that is not 64 lower-case hexadecimal characters"})
  void shouldRefuseAnEntryItCannotRead(String entry, String problem) {
    // when / then
    assertThatThrownBy(() -> new OpsProperties(List.of(BOB + ":" + BOB_KEY_HASH, entry)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.ops.operators entry 2 " + problem);
  }

  @Test
  void shouldRefuseANameLongerThanSixtyFourCharacters() {
    // given
    var entry = "a".repeat(65) + ":" + ALICE_KEY_HASH;

    // when / then
    assertThatThrownBy(() -> new OpsProperties(List.of(entry)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.ops.operators entry 1 has a name that is not 1 to 64 letters, digits, '.', '_', '-' "
        + "or '@'");
  }

  @Test
  void shouldRefuseARepeatedName() {
    // when / then
    assertThatThrownBy(() -> new OpsProperties(List.of(ALICE + ":" + ALICE_KEY_HASH, ALICE + ":" + BOB_KEY_HASH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.ops.operators entry 2 repeats the name of an earlier entry");
  }

  @Test
  void shouldRefuseARepeatedKeyHash() {
    // when / then
    assertThatThrownBy(() -> new OpsProperties(List.of(ALICE + ":" + ALICE_KEY_HASH, BOB + ":" + ALICE_KEY_HASH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.ops.operators entry 2 repeats the key hash of an earlier entry");
  }

  @Test
  void shouldNeverPrintAKeyHash() {
    // when
    var actual = new OperatorEntry(ALICE, ALICE_KEY_HASH).toString();

    // then
    assertThat(actual).isEqualTo("OperatorEntry[name=ops-alice]");
  }
}
