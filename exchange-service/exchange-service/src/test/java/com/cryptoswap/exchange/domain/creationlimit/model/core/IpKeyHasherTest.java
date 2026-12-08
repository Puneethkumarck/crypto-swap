package com.cryptoswap.exchange.domain.creationlimit.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IpKeyHasherTest {

  private static final String SECRET = "0123456789abcdef0123456789abcdef";

  private final IpKeyHasher hasher = new IpKeyHasher(SECRET);

  @Test
  void shouldHashTheIpv4AddressUnderTheSecret() {
    // when
    var actual = hasher.keyOf(ClientAddress.parse("198.51.100.4"));

    // then
    assertThat(actual).isEqualTo(new IpKey("121dd92cede208e30748abf0f55f6d6c7804225e2d371ec12dd599d3e5e34a26"));
  }

  @Test
  void shouldHashTheIpv6AddressBySixtyFourBitPrefix() {
    // when
    var actual = hasher.keyOf(ClientAddress.parse("2001:db8:1:2::1"));

    // then
    assertThat(actual).isEqualTo(new IpKey("1f85a563abddcff8942b6a8ab488180fd761f07508cc5cfe5bdd298a8ff86969"));
  }

  @Test
  void shouldGiveOneKeyWithinOneSixtyFourBitPrefix() {
    // given
    var first = hasher.keyOf(ClientAddress.parse("2001:db8:1:2::1"));

    // when
    var actual = hasher.keyOf(ClientAddress.parse("2001:db8:1:2:ffff::9"));

    // then
    assertThat(actual).isEqualTo(first);
  }

  @Test
  void shouldGiveAnotherKeyForAnotherSixtyFourBitPrefix() {
    // given
    var first = hasher.keyOf(ClientAddress.parse("2001:db8:1:2::1"));

    // when
    var actual = hasher.keyOf(ClientAddress.parse("2001:db8:1:3::1"));

    // then
    assertThat(actual).isNotEqualTo(first);
  }

  @Test
  void shouldGiveAnotherKeyUnderAnotherSecret() {
    // given
    var other = new IpKeyHasher("fedcba9876543210fedcba9876543210");

    // when
    var actual = other.keyOf(ClientAddress.parse("198.51.100.4"));

    // then
    assertThat(actual)
      .isNotEqualTo(hasher.keyOf(ClientAddress.parse("198.51.100.4")))
      .isNotEqualTo(new IpKey("26bb0d1e10491846a25632feee4cc66d5973300a919e6552e8f85fdb0127b14b"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "0123456789abcdef0123456789abcde"})
  void shouldRefuseASecretShorterThanThirtyTwoCharacters(String secret) {
    // when / then
    assertThatThrownBy(() -> new IpKeyHasher(secret))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The IP key secret must be at least 32 characters");
  }
}
