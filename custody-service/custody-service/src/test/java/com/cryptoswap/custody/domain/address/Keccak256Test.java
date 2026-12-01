package com.cryptoswap.custody.domain.address;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Keccak256Test {

  // Published Keccak-256 digests; SHA3-256 of the empty input would be a7ffc6f8....
  @ParameterizedTest
  @CsvSource({
    "'', c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470",
    "abc, 4e03657aea45a94fc7d47ba826c8d667c0d1e6e33a64a036ec44f58fa12d6c45",
    "The quick brown fox jumps over the lazy dog, 4d741b6f1eb29cb2a9b9911c82f56fa8d73b04959d3d9d222895df6c0b28aa15"})
  void shouldHashAsEthereumDoes(String input, String expectedHex) {
    // when
    var digest = Keccak256.digest(input.getBytes(StandardCharsets.US_ASCII));

    // then
    assertThat(HexFormat.of().formatHex(digest)).isEqualTo(expectedHex);
  }

  // The rate is 136 bytes: 135 zero bytes and the padding fill one block, 136 need a second.
  // Expected digests from `openssl dgst -keccak-256`.
  @ParameterizedTest
  @CsvSource({
    "135, 29e3704feeca7fb9ba229f0fa04d9b36449cf3ad6e1d85d9cfff3a10df9abc3e",
    "136, 3a5912a7c5faa06ee4fe906253e339467a9ce87d533c65be3c15cb231cdb25f9"})
  void shouldHashInputsAtTheBlockBoundary(int length, String expectedHex) {
    // given
    var input = new byte[length];

    // when
    var digest = Keccak256.digest(input);

    // then
    assertThat(HexFormat.of().formatHex(digest)).isEqualTo(expectedHex);
  }
}
