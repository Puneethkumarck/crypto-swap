import { addressFromQr } from "./qr-address";

describe("addressFromQr", () => {
  it.each([
    ["a plain address", "bc1qrecipient", "bc1qrecipient"],
    ["a plain address with spaces around it", "  0xRecipient\n", "0xRecipient"],
    ["a Bitcoin payment URI with an amount", "bitcoin:bc1qrecipient?amount=0.5", "bc1qrecipient"],
    ["a Bitcoin URI with an upper-case scheme", "BITCOIN:bc1qrecipient", "bc1qrecipient"],
    ["an Ethereum URI with a chain and a value", "ethereum:0xRecipient@1?value=1e18", "0xRecipient"],
    ["an Ethereum URI with a pay- prefix", "ethereum:pay-0xRecipient@1", "0xRecipient"],
    [
      "an ERC-20 transfer URI, whose path names the token contract",
      "ethereum:0xTokenContract@1/transfer?address=0xRecipient&uint256=1000000",
      "0xRecipient",
    ],
  ])("takes the address from %s", (_, text, address) => {
    expect(addressFromQr(text)).toBe(address);
  });

  it("gives nothing for an ERC-20 transfer URI without a recipient", () => {
    expect(addressFromQr("ethereum:0xTokenContract/transfer?uint256=1")).toBe("");
  });
});
