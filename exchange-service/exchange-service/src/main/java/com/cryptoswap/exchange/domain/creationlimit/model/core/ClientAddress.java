package com.cryptoswap.exchange.domain.creationlimit.model.core;

import com.cryptoswap.exchange.domain.exceptions.InvalidClientAddressException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

// The address a Guest's creation came from, as the ingress wrote it in X-Client-IP (ADR-0027). Only a literal is
// read, never a name to look up: IPv4 as four dotted decimals, or IPv6, an IPv4-mapped one counting as its IPv4
// address. A list, a zone ID or brackets are refused. It is personal data, so it is never shown and never stored:
// only its IpKey is.
public final class ClientAddress {

  private static final Pattern DOTTED_QUAD = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
  private static final Pattern IPV6_CHARACTERS = Pattern.compile("[0-9A-Fa-f:.]+");
  private static final int IPV6_BYTES = 16;

  private final byte[] bytes;

  private ClientAddress(byte[] bytes) {
    this.bytes = bytes;
  }

  public static ClientAddress parse(String value) {
    var looksLikeIpv6 = value.contains(":");
    var pattern = looksLikeIpv6 ? IPV6_CHARACTERS : DOTTED_QUAD;
    if (!pattern.matcher(value).matches()) {
      throw InvalidClientAddressException.notOneAddress();
    }
    try {
      var address = looksLikeIpv6 ? Inet6Address.ofLiteral(value) : InetAddress.ofLiteral(value);
      return new ClientAddress(address.getAddress());
    } catch (IllegalArgumentException e) {
      throw InvalidClientAddressException.notOneAddress();
    }
  }

  // 4 bytes for IPv4, 16 for IPv6.
  public byte[] bytes() {
    return bytes.clone();
  }

  public boolean isIpv6() {
    return bytes.length == IPV6_BYTES;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof ClientAddress address && Arrays.equals(bytes, address.bytes);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(bytes);
  }

  // Never the address itself, so a log line or an exception message cannot carry it.
  @Override
  public String toString() {
    return "ClientAddress[hidden]";
  }
}
