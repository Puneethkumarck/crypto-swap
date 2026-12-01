import { checkAmount } from "./amount";

const BTC = { code: "BTC", network: "BITCOIN", decimals: 8 } as const;
const USDT = { code: "USDT", network: "ETHEREUM", decimals: 6 } as const;
const NOT_A_POSITIVE_NUMBER = "The amount must be a positive number such as 0.5";

describe("checkAmount", () => {
  it.each(["0.5", "1", "100", "0.00000001", "0.5000000000", "007.25"])("accepts %s BTC", (text) => {
    expect(checkAmount(text, BTC)).toEqual({ ok: true });
  });

  it.each(["0", "0.000", "-1", "+1", "abc", "1e-3", "1,5", ".5", "1.", " 1", "1 ", "1.2.3", "１"])(
    "refuses %j as not a positive number",
    (text) => {
      expect(checkAmount(text, BTC)).toEqual({ ok: false, message: NOT_A_POSITIVE_NUMBER });
    },
  );

  it("refuses more decimal places than the Asset allows", () => {
    expect(checkAmount("0.123456789", BTC)).toEqual({ ok: false, message: "BTC allows at most 8 decimal places" });
  });

  it("counts the decimals of the Asset on the side", () => {
    expect(checkAmount("1.0000001", USDT)).toEqual({ ok: false, message: "USDT allows at most 6 decimal places" });
  });
});
