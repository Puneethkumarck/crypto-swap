import { vi } from "vitest";

// A stand-in for exchange-service's guest routes in unit tests: each route answers what the test sets,
// and every request is recorded. Install it with vi.stubGlobal("fetch", fake.fetch).

export type FakeAnswer = { status: number; body?: unknown } | "no answer";
export type FakeCall = { url: URL; method: string; headers: Headers; body: unknown };
type Responder = (query: URLSearchParams, call: FakeCall) => FakeAnswer | Promise<FakeAnswer>;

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

export const EXCHANGE_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";

// exchange-service's answer to a creation of 0.5 BTC sent for ETH (exchange-creation spec).
export function exchangeBody(overrides: Record<string, unknown> = {}) {
  return {
    exchangeId: EXCHANGE_ID,
    status: "WAITING",
    send: "BTC",
    receive: "ETH",
    side: "SEND",
    sendAmount: { value: "0.5", asset: "BTC" },
    receiveAmount: { value: "9.93905", asset: "ETH" },
    depositAddress: "bc1qdeposit",
    depositDeadline: "2026-12-03T10:00:00Z",
    ...overrides,
  };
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
  ]);
  const calls: FakeCall[] = [];

  const fetch = vi.fn(async (input: RequestInfo | URL): Promise<Response> => {
    const request = input instanceof Request ? input : new Request(input);
    const url = new URL(request.url);
    const text = request.method === "GET" ? "" : await request.text();
    const call: FakeCall = {
      url,
      method: request.method,
      headers: request.headers,
      body: text ? JSON.parse(text) : undefined,
    };
    calls.push(call);
    const responder = responders.get(url.pathname);
    const answer: FakeAnswer = responder ? await responder(url.searchParams, call) : { status: 404 };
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
  };
}
