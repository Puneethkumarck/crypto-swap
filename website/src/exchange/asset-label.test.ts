import { assetLabel } from "./asset-label";

describe("assetLabel", () => {
  it.each([
    [{ code: "BTC", network: "BITCOIN", decimals: 8 }, "BTC on Bitcoin"],
    [{ code: "ETH", network: "ETHEREUM", decimals: 18 }, "ETH on Ethereum"],
    [{ code: "USDT", network: "ETHEREUM", decimals: 6 }, "USDT on ERC-20"],
    [{ code: "USDC", network: "ETHEREUM", decimals: 6 }, "USDC on ERC-20"],
  ] as const)("labels %o as %s", (asset, label) => {
    expect(assetLabel(asset)).toBe(label);
  });

  it("names the network of a token on a network with no token standard", () => {
    expect(assetLabel({ code: "USDT", network: "BITCOIN", decimals: 6 })).toBe("USDT on Bitcoin");
  });
});
