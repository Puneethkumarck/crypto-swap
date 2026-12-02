// A high surrogate without a low one after it, or a low surrogate without a high one before it.
const LONE_SURROGATE = /[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g;

// Text with each lone surrogate (half an emoji from a cut paste) replaced with U+FFFD, so encodeURIComponent
// takes it without throwing. String.prototype.toWellFormed does this, but Firefox before 119 lacks it and
// Next.js's default targets include Firefox 111.
export function wellFormed(text: string): string {
  return text.replace(LONE_SURROGATE, "�");
}
