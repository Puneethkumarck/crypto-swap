import { render, screen } from "@testing-library/react";

import { fakeExchangeService } from "@/test/fake-exchange-service";

import HomePage from "./page";

describe("HomePage", () => {
  beforeEach(() => {
    vi.stubGlobal("fetch", fakeExchangeService().fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  async function openHomePage(searchParams: Record<string, string | string[] | undefined> = {}) {
    render(await HomePage({ searchParams: Promise.resolve(searchParams) }));
    await screen.findByRole("form", { name: "Exchange" });
  }

  const chosenPair = () => [
    screen.getByRole<HTMLSelectElement>("combobox", { name: "Coin to send" }).value,
    screen.getByRole<HTMLSelectElement>("combobox", { name: "Coin to get" }).value,
  ];

  it("shows a heading that names crypto-swap and the exchange form", async () => {
    await openHomePage();

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(/crypto-swap/i);
    expect(screen.getByRole("form", { name: "Exchange" })).toBeInTheDocument();
  });

  it("opens the form with the pair a link names, in any letter case", async () => {
    await openHomePage({ send: "usdt", receive: "Btc" });

    expect(chosenPair()).toEqual(["USDT", "BTC"]);
  });

  it("opens the default pair for a link that names a parameter twice", async () => {
    await openHomePage({ send: ["USDT", "ETH"], receive: "BTC" });

    expect(chosenPair()).toEqual(["BTC", "ETH"]);
  });
});
