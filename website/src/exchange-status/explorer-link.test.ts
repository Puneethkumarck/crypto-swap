import { explorerLink } from "./explorer-link";

describe("explorerLink", () => {
  it("links a Bitcoin transaction to mempool.space", () => {
    expect(explorerLink("BITCOIN", "9f2c")).toBe("https://mempool.space/tx/9f2c");
  });

  it("links an Ethereum transaction to Etherscan", () => {
    expect(explorerLink("ETHEREUM", "0xab12")).toBe("https://etherscan.io/tx/0xab12");
  });

  it("gives no link for a network it does not know", () => {
    expect(explorerLink("SOLANA", "5h3k")).toBeUndefined();
  });

  it("encodes a hash with / and ? so the link stays on the transaction page", () => {
    expect(explorerLink("BITCOIN", "../a?b")).toBe("https://mempool.space/tx/..%2Fa%3Fb");
  });

  it("replaces a lone surrogate rather than failing", () => {
    expect(explorerLink("BITCOIN", "ab\uD83D")).toBe("https://mempool.space/tx/ab%EF%BF%BD");
  });
});
