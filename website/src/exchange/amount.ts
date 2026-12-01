import type { Asset } from "@/api/guest-api";

// The amount rules exchange-service applies (guest-estimate spec), checked before asking it, so an amount it
// would refuse never leaves the browser. Amounts stay text: never a binary floating-point number (ADR-0013).

export type AmountCheck = { ok: true } | { ok: false; message: string };

const PLAIN_DECIMAL = /^[0-9]+(\.[0-9]+)?$/;
const ONLY_ZEROS = /^[0.]+$/;

export function checkAmount(text: string, asset: Asset): AmountCheck {
  if (!PLAIN_DECIMAL.test(text) || ONLY_ZEROS.test(text)) {
    return { ok: false, message: "The amount must be a positive number such as 0.5" };
  }
  const fraction = text.split(".")[1] ?? "";
  if (fraction.replace(/0+$/, "").length > asset.decimals) {
    return { ok: false, message: `${asset.code} allows at most ${asset.decimals} decimal places` };
  }
  return { ok: true };
}
