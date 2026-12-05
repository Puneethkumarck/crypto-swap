package com.cryptoswap.exchange.domain.creationlimit.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.InvalidClientAddressException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClientAddressTest {

  @Test
  void shouldReadAnIpv4Address() {
    // when
    var actual = ClientAddress.parse("198.51.100.4");

    // then
    assertThat(actual.bytes()).containsExactly(198, 51, 100, 4);
  }

  @Test
  void shouldReadAnIpv4MappedIpv6AddressAsItsIpv4Address() {
    // when
    var actual = ClientAddress.parse("::ffff:198.51.100.4");

    // then
    assertThat(actual).isEqualTo(ClientAddress.parse("198.51.100.4"));
  }

  @Test
  void shouldReadAnIpv6Address() {
    // when
    var actual = ClientAddress.parse("2001:db8:1:2::1");

    // then
    assertThat(actual.bytes()).hasSize(16);
    assertThat(actual).isEqualTo(ClientAddress.parse("2001:0db8:0001:0002:0000:0000:0000:0001"));
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "",
    "example.com",
    "localhost",
    "198.51.100.4, 203.0.113.7",
    "999.1.1.1",
    // Legacy IPv4 forms the JDK reads, which no ingress writes.
    "1.2.3",
    "3325256708",
    " 198.51.100.4",
    "198.51.100.4 ",
    "[2001:db8::1]",
    "fe80::1%1",
    "fe80::1%eth0",
    "2001:db8::g"})
  void shouldRefuseAValueThatIsNotOneAddressLiteral(String value) {
    // when / then
    assertThatThrownBy(() -> ClientAddress.parse(value))
      .isInstanceOf(InvalidClientAddressException.class)
      .hasMessage("The X-Client-IP header must hold one IP address");
  }

  @Test
  void shouldNeverShowTheAddress() {
    // when
    var actual = ClientAddress.parse("198.51.100.4").toString();

    // then
    assertThat(actual).doesNotContain("198").isEqualTo("ClientAddress[hidden]");
  }
}
