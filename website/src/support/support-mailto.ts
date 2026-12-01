export type SupportRequest = { message: string; exchangeId: string };

// RFC 6068 wants line breaks in a mailto body as CRLF.
const LINE_BREAK = "\r\n";

// A mailto link for the Guest's mail client. Each value is encoded as a URI component: URLSearchParams would write
// spaces as "+", which mail clients show as they are.
export function supportMailto(address: string, request: SupportRequest): string {
  const exchangeId = request.exchangeId.trim();
  const message = request.message.replace(/\r?\n/g, LINE_BREAK);
  const subject = exchangeId ? `Exchange ${exchangeId}` : "Support request";
  const body = exchangeId ? `${message}${LINE_BREAK}${LINE_BREAK}Exchange ID: ${exchangeId}` : message;
  return `mailto:${address}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`;
}
