import { newAttempt, newIdempotencyKey } from "./creation-secrets";

const VERSION_4_UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const BASE64URL_43 = /^[A-Za-z0-9_-]{43}$/;

describe("newAttempt", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("makes a version 4 UUID key and a 43-character base64url secret", () => {
    const attempt = newAttempt();

    expect(attempt.idempotencyKey).toMatch(VERSION_4_UUID);
    expect(attempt.actionSecret).toMatch(BASE64URL_43);
  });

  it("makes a version 4 UUID key where the browser has no crypto.randomUUID, as on plain HTTP", () => {
    vi.stubGlobal("crypto", { getRandomValues: crypto.getRandomValues.bind(crypto) });

    try {
      expect(newAttempt().idempotencyKey).toMatch(VERSION_4_UUID);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("makes new values each time", () => {
    const first = newAttempt();
    const second = newAttempt();

    expect(second.idempotencyKey).not.toBe(first.idempotencyKey);
    expect(second.actionSecret).not.toBe(first.actionSecret);
  });

  it("encodes the random bytes in base64url", () => {
    vi.spyOn(crypto, "getRandomValues").mockImplementation((array) => {
      (array as Uint8Array).fill(0xfb);
      return array;
    });

    const attempt = newAttempt();

    // In base64, 32 bytes of 0xfb are "+/v7" ten times then "+/s=": base64url swaps + and / and drops the "=".
    expect(attempt.actionSecret).toBe("-_v7".repeat(10) + "-_s");
  });
});

describe("newIdempotencyKey", () => {
  it("makes a new version 4 UUID each time", () => {
    const first = newIdempotencyKey();
    const second = newIdempotencyKey();

    expect(first).toMatch(VERSION_4_UUID);
    expect(second).toMatch(VERSION_4_UUID);
    expect(second).not.toBe(first);
  });
});
