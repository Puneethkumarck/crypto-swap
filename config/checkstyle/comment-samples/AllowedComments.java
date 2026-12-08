package samples;

import java.util.List;

class AllowedComments {

  private static final String URL = "http://localhost:8080/internal/v1/**";
  private static final String BLOCK = "/* not a comment */";
  private static final String TEXT = """
    // not a comment either
    /* nor this */
    """;

  // @formatter:off
  private static final List<String> TABLE = List.of(
    "a",
    "b");
  // @formatter:on

  // TODO(#149): an allowed to-do
  void todo() {
  }

  // The reason for the suppression, on the line above it.
  @SuppressWarnings("unchecked")
  List<String> above(Object value) {
    return (List<String>) value;
  }

  @SuppressWarnings("unchecked") // The reason, on the same line.
  List<String> sameLine(Object value) {
    return (List<String>) value;
  }

  String port() {
    return "http://localhost:51001"; // fixed-port-ok: a CORS origin nothing binds
  }

  void test() {
    // given
    var given = 1;

    // when
    var actual = given + 1;

    // then
    assert actual == 2;
  }

  void thrown() {
    // when / then
    assert URL != null;
  }
}
