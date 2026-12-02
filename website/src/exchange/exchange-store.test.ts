import type { Exchange } from "@/api/guest-api";
import { EXCHANGE_ID } from "@/test/fake-exchange-service";

import { keepExchange, STORAGE_KEY } from "./exchange-store";

const EXCHANGE: Exchange = {
  exchangeId: EXCHANGE_ID,
  status: "WAITING",
  pair: { send: "BTC", receive: "ETH" },
  side: "SEND",
  sendAmount: { value: "0.5", asset: "BTC" },
  receiveAmount: { value: "9.93905", asset: "ETH" },
  depositAddress: "bc1qdeposit",
  depositDeadline: "2026-12-03T10:00:00Z",
};
const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const NOW = new Date("2026-12-02T10:00:00Z");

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
