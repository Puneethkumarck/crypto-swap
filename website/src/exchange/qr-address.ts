// The Recipient Address held by a scanned QR code. Wallets show either the address alone or a payment URI
// (BIP 21 for Bitcoin, EIP 681 for Ethereum). In an ERC-20 transfer URI the path names the token contract,
// and the recipient is its `address` parameter: taking the path would pay the token contract.

const URI = /^([a-z][a-z0-9+.-]*):(.*)$/i;

export function addressFromQr(text: string): string {
  const trimmed = text.trim();
  const uri = URI.exec(trimmed);
  if (!uri) {
    return trimmed;
  }
  const rest = uri[2] ?? "";
  const [target = "", query = ""] = splitOnce(rest, "?");
  if (/\/transfer$/i.test(target)) {
    return new URLSearchParams(query).get("address")?.trim() ?? "";
  }
  const address = target.split("@")[0] ?? "";
  return address.replace(/^pay-/i, "").trim();
}

function splitOnce(text: string, separator: string): [string, string] {
  const at = text.indexOf(separator);
  return at < 0 ? [text, ""] : [text.slice(0, at), text.slice(at + 1)];
}
