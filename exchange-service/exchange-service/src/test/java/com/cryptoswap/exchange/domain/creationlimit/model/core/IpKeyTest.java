package com.cryptoswap.exchange.domain.creationlimit.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IpKeyTest {

  private static final String KEY = "121dd92cede208e30748abf0f55f6d6c7804225e2d371ec12dd599d3e5e34a26";

  @ParameterizedTest
  @ValueSource(strings = {"", "121DD92CEDE208E30748ABF0F55F6D6C7804225E2D371EC12DD599D3E5E34A26", "121dd92c"})
  void shouldRefuseAnythingButSixtyFourLowerCaseHexCharacters(String value) {
    // when / then
    assertThatThrownBy(() -> new IpKey(value))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An IP key is 64 lower-case hexadecimal characters");
  }

  @Test
  void shouldNeverShowTheKey() {
    // when
    var actual = new IpKey(KEY).toString();

    // then
    assertThat(actual).isEqualTo("IpKey[hidden]");
  }
}
