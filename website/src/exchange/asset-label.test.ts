import { assetLabel, networkLabel } from "./asset-label";

describe("assetLabel", () => {
  it.each([
    [{ code: "BTC", network: "BITCOIN", decimals: 8 }, "BTC on Bitcoin"],
    [{ code: "ETH", network: "ETHEREUM", decimals: 18 }, "ETH on Ethereum"],
    [{ code: "USDT", network: "ETHEREUM", decimals: 6 }, "USDT on ERC-20"],
    [{ code: "USDC", network: "ETHEREUM", decimals: 6 }, "USDC on ERC-20"],
  ] as const)("labels %o as %s", (asset, label) => {
    expect(assetLabel(asset)).toBe(label);
  });

  it("names a network the website does not know by exchange-service's name for it", () => {
    const asset = { code: "USDT", network: "TRON", decimals: 6 } as unknown as Parameters<typeof assetLabel>[0];

    expect(assetLabel(asset)).toBe("USDT on TRON");
  });

  it("names the network of a token on a network with no token standard", () => {
    expect(assetLabel({ code: "USDT", network: "BITCOIN", decimals: 6 })).toBe("USDT on Bitcoin");
  });
});

describe("networkLabel", () => {
  it.each([
    [{ code: "BTC", network: "BITCOIN", decimals: 8 }, "Bitcoin"],
    [{ code: "ETH", network: "ETHEREUM", decimals: 18 }, "Ethereum"],
    [{ code: "USDT", network: "ETHEREUM", decimals: 6 }, "Ethereum (ERC-20)"],
  ] as const)("names the network of %o as %s", (asset, label) => {
    expect(networkLabel(asset)).toBe(label);
  });

  it("names a network the website does not know by exchange-service's name for it", () => {
    const asset = { code: "USDT", network: "TRON", decimals: 6 } as unknown as Parameters<typeof networkLabel>[0];

    expect(networkLabel(asset)).toBe("TRON");
  });
});
