import type { Exchange } from "@/api/guest-api";
import { EXCHANGE_ID } from "@/test/fake-exchange-service";

import { newAttempt } from "./creation-secrets";
import { keepExchange, keptActionSecret, keptExchanges, STORAGE_KEY } from "./exchange-store";

const EXCHANGE: Exchange = {
  exchangeId: EXCHANGE_ID,
  status: "WAITING",
  send: "BTC",
  receive: "ETH",
  side: "SEND",
  sendAmount: { value: "0.5", asset: "BTC" },
  receiveAmount: { value: "9.93905", asset: "ETH" },
  depositAddress: "bc1qdeposit",
  depositDeadline: "2026-12-03T10:00:00Z",
};
const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const NOW = new Date("2026-12-02T10:00:00Z");
const OTHER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
const THIRD_ID = "1d3f5a7c-9e2b-4d6f-8a1c-3e5b7d9f1a2c";

describe("keepExchange", () => {
  afterEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
  });

  const stored = () => JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "null") as unknown;

  it("keeps the Exchange and its action secret under the Exchange ID", () => {
    const kept = keepExchange(EXCHANGE, SECRET, NOW);

    expect(kept).toBe(true);
    expect(stored()).toEqual({
      [EXCHANGE_ID]: { exchange: EXCHANGE, actionSecret: SECRET, createdAt: "2026-12-02T10:00:00.000Z" },
    });
  });

  it("keeps the Exchanges stored before", () => {
    const earlier = { exchange: { ...EXCHANGE, exchangeId: "earlier" }, actionSecret: "s", createdAt: "x" };
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify({ earlier }));

    keepExchange(EXCHANGE, SECRET, NOW);

    expect(stored()).toEqual({
      earlier,
      [EXCHANGE_ID]: { exchange: EXCHANGE, actionSecret: SECRET, createdAt: "2026-12-02T10:00:00.000Z" },
    });
  });

  it("replaces stored text it cannot read", () => {
    window.localStorage.setItem(STORAGE_KEY, "not json");

    keepExchange(EXCHANGE, SECRET, NOW);

    expect(Object.keys(stored() as object)).toEqual([EXCHANGE_ID]);
  });

  it("reports a storage that refuses the write without throwing", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new DOMException("The quota has been exceeded.", "QuotaExceededError");
    });

    expect(keepExchange(EXCHANGE, SECRET, NOW)).toBe(false);
  });
});

describe("keptExchanges", () => {
  afterEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
  });

  const store = (kept: unknown) => window.localStorage.setItem(STORAGE_KEY, JSON.stringify(kept));
  const entry = (exchangeId: string, createdAt: string, overrides: Record<string, unknown> = {}) => ({
    exchange: { ...EXCHANGE, exchangeId },
    actionSecret: SECRET,
    createdAt,
    ...overrides,
  });

  it("lists the kept Exchanges newest first, without their action secrets", () => {
    const older = entry(EXCHANGE_ID, "2026-12-01T09:00:00.000Z");
    const newer = entry(OTHER_ID, "2026-12-02T09:00:00.000Z", {
      exchange: { ...EXCHANGE, exchangeId: OTHER_ID, sendAmount: { value: "100", asset: "USDT" }, receive: "BTC" },
    });
    store({ [EXCHANGE_ID]: older, [OTHER_ID]: newer });

    expect(keptExchanges()).toEqual([
      { exchangeId: OTHER_ID, sendAmount: { value: "100", asset: "USDT" }, receive: "BTC", createdAt: newer.createdAt },
      {
        exchangeId: EXCHANGE_ID,
        sendAmount: { value: "0.5", asset: "BTC" },
        receive: "ETH",
        createdAt: older.createdAt,
      },
    ]);
  });

  it("lists an Exchange kept with a secret the browser made, and finds that secret", () => {
    const { actionSecret } = newAttempt();

    keepExchange(EXCHANGE, actionSecret, NOW);

    expect(keptExchanges()?.map((listed) => listed.exchangeId)).toEqual([EXCHANGE_ID]);
    expect(keptActionSecret(EXCHANGE_ID)).toBe(actionSecret);
  });

  it("lists nothing when nothing is kept", () => {
    expect(keptExchanges()).toEqual([]);
  });

  it("answers the same list while the stored text is unchanged, and a new one once it changes", () => {
    store({ [EXCHANGE_ID]: entry(EXCHANGE_ID, "2026-12-01T09:00:00.000Z") });
    const first = keptExchanges();

    expect(keptExchanges()).toBe(first);

    keepExchange({ ...EXCHANGE, exchangeId: "7c9e6679-7425-40de-944b-e07fc1f90ae7" }, SECRET, NOW);
    expect(keptExchanges()).not.toBe(first);
    expect(keptExchanges()).toHaveLength(2);
  });

  it.each([
    ["text that is not JSON", "not json"],
    ["a list", "[]"],
    ["null", "null"],
  ])("lists nothing for %s", (_case, text) => {
    window.localStorage.setItem(STORAGE_KEY, text);

    expect(keptExchanges()).toEqual([]);
  });

  it.each([
    ["no Exchange", OTHER_ID, { actionSecret: SECRET, createdAt: "2026-12-02T09:00:00.000Z" }],
    ["no action secret", OTHER_ID, entry(OTHER_ID, "2026-12-02T09:00:00.000Z", { actionSecret: undefined })],
    ["a malformed action secret", OTHER_ID, entry(OTHER_ID, "2026-12-02T09:00:00.000Z", { actionSecret: "abc" })],
    ["no creation time", OTHER_ID, entry(OTHER_ID, "not a time")],
    [
      "no amount sent",
      OTHER_ID,
      entry(OTHER_ID, "2026-12-02T09:00:00.000Z", { exchange: { exchangeId: OTHER_ID, receive: "ETH" } }),
    ],
    [
      "no coin to get",
      OTHER_ID,
      entry(OTHER_ID, "2026-12-02T09:00:00.000Z", {
        exchange: { exchangeId: OTHER_ID, sendAmount: EXCHANGE.sendAmount },
      }),
    ],
    ["an Exchange ID other than its key", OTHER_ID, entry(THIRD_ID, "2026-12-02T09:00:00.000Z")],
    ["an Exchange ID that is not a UUID", "bad", entry("bad", "2026-12-02T09:00:00.000Z")],
    ["a number", OTHER_ID, 7],
  ])("leaves out an entry with %s and lists the others", (_case, key, bad) => {
    const good = entry(EXCHANGE_ID, "2026-12-01T09:00:00.000Z");
    store({ [key]: bad, [EXCHANGE_ID]: good });

    expect(keptExchanges()?.map((listed) => listed.exchangeId)).toEqual([EXCHANGE_ID]);
  });

  it("reports a storage that refuses the read without throwing", () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new DOMException("The operation is insecure.", "SecurityError");
    });

    expect(keptExchanges()).toBeNull();
  });
});

describe("keptActionSecret", () => {
  afterEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
  });

  it("finds the action secret kept for the Exchange", () => {
    keepExchange(EXCHANGE, SECRET, NOW);

    expect(keptActionSecret(EXCHANGE_ID)).toBe(SECRET);
  });

  it("finds the action secret for an Exchange ID written in capitals", () => {
    keepExchange(EXCHANGE, SECRET, NOW);

    expect(keptActionSecret(EXCHANGE_ID.toUpperCase())).toBe(SECRET);
  });

  it("finds none for an Exchange this browser did not keep", () => {
    keepExchange(EXCHANGE, SECRET, NOW);

    expect(keptActionSecret("7c9e6679-7425-40de-944b-e07fc1f90ae7")).toBeNull();
  });

  it("finds none that is malformed", () => {
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({ [EXCHANGE_ID]: { exchange: EXCHANGE, actionSecret: "abc", createdAt: NOW.toISOString() } }),
    );

    expect(keptActionSecret(EXCHANGE_ID)).toBeNull();
  });

  it("finds none under a name every object inherits", () => {
    expect(keptActionSecret("__proto__")).toBeNull();
    expect(keptActionSecret("toString")).toBeNull();
  });

  it("finds none when storage refuses the read", () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new DOMException("The operation is insecure.", "SecurityError");
    });

    expect(keptActionSecret(EXCHANGE_ID)).toBeNull();
  });
});
