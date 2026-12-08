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
    // then: with text after the marker
    // given a thing
    // TODO(#12): 
    // fixed-port-ok-ish any explanation at all
    // commented(); out code;
  }

  int afterCode = 0; // given
  int empty = 0; //
  /* given */
  /* */
  /**/
  /** Javadoc. */
  void javadoc() {
  }

  // An essay that mentions @SuppressWarnings("x") passes itself.
  String text = "@SuppressWarnings("; // any comment

  private int above = 0; // an explanation on the line above a suppression
  @SuppressWarnings("unused")
  void below() {
  }

  @SuppressWarnings("unused") /* a block comment on the annotation's line */
  void blockOnAnnotation() {
  }
}
