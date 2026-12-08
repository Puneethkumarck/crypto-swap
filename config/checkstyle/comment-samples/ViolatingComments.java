package samples;

// An explanatory comment above a class.
class ViolatingComments {

  private int count = 0; // A comment after code.

  /* A block comment. */
  void block() {
  }

  // A comment two lines above a suppression.

  @SuppressWarnings("unused")
  void suppressed() {
  }

  void markers() {
    // when then
    // given:
    // Then
    // TODO without an issue
    // TODO(#149) without a colon
    // @formatter:off please
    //
  }
}
