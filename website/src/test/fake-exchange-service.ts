import { vi } from "vitest";

// A stand-in for exchange-service's guest routes in unit tests: each route answers what the test sets,
// and every request is recorded. Install it with vi.stubGlobal("fetch", fake.fetch).

export type FakeAnswer = { status: number; body?: unknown } | "no answer";
export type FakeCall = { url: URL; method: string; headers: Headers; body: unknown };
type Responder = (query: URLSearchParams, url: URL) => FakeAnswer | Promise<FakeAnswer>;

// The read of one Exchange answers on every path under this prefix; its responder gets the URL to read the ID from.
export const EXCHANGES = "/v1/guest/exchanges/";
export const EXCHANGE_ID = "0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b";
// Where that Exchange takes the Refund Address it waits for in Refund Pending (#31). A route registered by its whole
// path answers before the read's prefix.
export const REFUND_ADDRESS = `${EXCHANGES}${EXCHANGE_ID}/refund-address`;
// Where that Exchange takes the Guest's answer to a new Estimate in Awaiting Approval (#32).
export const APPROVAL = `${EXCHANGES}${EXCHANGE_ID}/approval`;

export const ASSETS = [
  { asset: "BTC", network: "BITCOIN", decimals: 8 },
  { asset: "ETH", network: "ETHEREUM", decimals: 18 },
  { asset: "USDT", network: "ETHEREUM", decimals: 6 },
  { asset: "USDC", network: "ETHEREUM", decimals: 6 },
];

const CODES = ["BTC", "ETH", "USDT", "USDC"];
export const PAIRS = CODES.flatMap((send) =>
  CODES.filter((receive) => receive !== send).map((receive) => ({ send, receive })),
);

export function limitsBody(send: string, receive: string, minimum = "0.00010061", maximum = "100") {
  return { send, receive, minimum: { value: minimum, asset: send }, maximum: { value: maximum, asset: send } };
}

export function estimateBody(
  send: string,
  receive: string,
  side: "SEND" | "RECEIVE",
  sendValue: string,
  receiveValue: string,
) {
  return {
    ...limitsBody(send, receive),
    side,
    sendAmount: { value: sendValue, asset: send },
    receiveAmount: { value: receiveValue, asset: receive },
  };
}

// The 0.5 BTC deposit of that Exchange, as exchange-service answers it in Confirming: 1 of the 2 confirmations
// a BTC deposit needs.
export function depositBody(overrides: Record<string, unknown> = {}) {
  return {
    transactionHash: "9f2c",
    amount: { value: "0.5", asset: "BTC" },
    confirmations: 1,
    requiredConfirmations: 2,
    ...overrides,
  };
}

// exchange-service's answer to a creation of 0.5 BTC sent for ETH, and to a read of that Exchange.
export function exchangeBody(overrides: Record<string, unknown> = {}) {
  return {
    exchangeId: EXCHANGE_ID,
    status: "WAITING",
    send: "BTC",
    receive: "ETH",
    side: "SEND",
    sendAmount: { value: "0.5", asset: "BTC" },
    receiveAmount: { value: "9.93905", asset: "ETH" },
    depositAddress: "bc1q-deposit",
    depositDeadline: "2026-12-03T14:05:00Z",
    delayed: false,
    ...overrides,
  };
}

// That Exchange in Refund Pending (#31): its 0.5 BTC deposit was outside the pair's limits and a refund is due, in
// this state: NO_REFUND_ADDRESS while it waits for one, REFUNDING once it was given.
export function refundPendingBody(state: string, overrides: Record<string, unknown> = {}) {
  return exchangeBody({
    status: "REFUND_PENDING",
    deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }),
    failedReason: "AMOUNT_OUTSIDE_LIMITS",
    refund: { state },
    ...overrides,
  });
}

// That Exchange in Awaiting Approval (#32): 1 BTC sent for an Estimate of 60000 USDT, the 1 BTC received and the rate
// moved against the Guest, so the new Estimate is 58700 USDT. The answer is left out until the Guest gives one.
export function awaitingApprovalBody(answer?: "APPROVED" | "DECLINED", overrides: Record<string, unknown> = {}) {
  return exchangeBody({
    status: "AWAITING_APPROVAL",
    receive: "USDT",
    sendAmount: { value: "1", asset: "BTC" },
    receiveAmount: { value: "60000", asset: "USDT" },
    deposit: depositBody({ amount: { value: "1", asset: "BTC" }, confirmations: 2, requiredConfirmations: 2 }),
    approval: {
      received: { value: "1", asset: "BTC" },
      receive: { value: "58700", asset: "USDT" },
      deadline: "2026-12-05T10:30:00Z",
      ...(answer ? { answer } : {}),
    },
    ...overrides,
  });
}

export function apiError(status: number, code: string, message: string, errors?: Record<string, string[]>): FakeAnswer {
  return {
    status,
    body: { code, message, status: String(status), ...(errors ? { details: { errors } } : {}) },
  };
}

export function fakeExchangeService() {
  const responders = new Map<string, Responder>([
    ["/v1/guest/assets", () => ({ status: 200, body: ASSETS })],
    ["/v1/guest/pairs", () => ({ status: 200, body: PAIRS })],
    ["/v1/guest/limits", (q) => ({ status: 200, body: limitsBody(q.get("send") ?? "", q.get("receive") ?? "") })],
    ["/v1/guest/exchanges", () => ({ status: 201, body: exchangeBody() })],
    [EXCHANGES, () => apiError(404, "CSW-EXC-0019", "No Exchange has this Exchange ID")],
    [REFUND_ADDRESS, () => ({ status: 200, body: refundPendingBody("REFUNDING") })],
    [APPROVAL, () => ({ status: 200, body: awaitingApprovalBody("APPROVED") })],
  ]);
  const calls: FakeCall[] = [];

  const fetch = vi.fn(async (input: RequestInfo | URL): Promise<Response> => {
    const request = input instanceof Request ? input : new Request(input);
    const url = new URL(request.url);
    const text = request.method === "GET" ? "" : await request.text();
    calls.push({ url, method: request.method, headers: request.headers, body: text ? JSON.parse(text) : undefined });
    const responder =
      responders.get(url.pathname) ?? (url.pathname.startsWith(EXCHANGES) ? responders.get(EXCHANGES) : undefined);
    const answer: FakeAnswer = responder ? await responder(url.searchParams, url) : { status: 404 };
    if (request.signal.aborted) {
      throw new DOMException("The operation was aborted.", "AbortError");
    }
    if (answer === "no answer") {
      throw new TypeError("Failed to fetch");
    }
    return new Response(answer.body === undefined ? null : JSON.stringify(answer.body), {
      status: answer.status,
      headers: { "Content-Type": "application/json" },
    });
  });

  return {
    fetch,
    on(path: string, responder: Responder) {
      responders.set(path, responder);
    },
    requestsTo(path: string) {
      return calls.filter((call) => call.url.pathname === path).map((call) => call.url);
    },
    callsTo(path: string) {
      return calls.filter((call) => call.url.pathname === path);
    },
    calls() {
      return [...calls];
    },
    exchangeReads() {
      return calls
        .filter((call) => call.method === "GET" && call.url.pathname.startsWith(EXCHANGES))
        .map((call) => call.url);
    },
  };
}
