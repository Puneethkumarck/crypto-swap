import { render, screen } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";

import { STORAGE_KEY } from "@/exchange/exchange-store";
import { EXCHANGE_ID, exchangeBody, fakeExchangeService } from "@/test/fake-exchange-service";

import TrackPage from "./page";

const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

describe("TrackPage", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    vi.stubGlobal("fetch", service.fetch);
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        [EXCHANGE_ID]: { exchange: exchangeBody(), actionSecret: SECRET, createdAt: "2026-12-02T10:00:00.000Z" },
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    window.localStorage.clear();
  });

  it("lists nothing, reads no storage and calls no service while the server renders it", () => {
    const getItem = vi.spyOn(Storage.prototype, "getItem");

    const html = renderToStaticMarkup(<TrackPage />);

    expect(html).toContain("Track an Exchange");
    expect(html).not.toContain(EXCHANGE_ID);
    expect(html).not.toContain(SECRET);
    expect(getItem).not.toHaveBeenCalled();
    expect(service.fetch).not.toHaveBeenCalled();
  });

  it("serves a form whose native submit, before the browser takes it over, carries no entry to any URL", () => {
    const html = renderToStaticMarkup(<TrackPage />);
    const served = new DOMParser().parseFromString(html, "text/html");
    const form = served.querySelector("form");
    const field = served.querySelector("input");
    field!.value = `https://crypto-swap.example/exchanges/${EXCHANGE_ID}#secret=${SECRET}`;

    expect(form).not.toBeNull();
    expect(form!.hasAttribute("action")).toBe(false);
    expect([...new FormData(form!).entries()]).toEqual([]);
  });

  it("lists the Exchanges created in this browser once in the browser", async () => {
    render(<TrackPage />);

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Track an Exchange");
    expect(await screen.findByRole("link", { name: EXCHANGE_ID })).toHaveAttribute("href", `/exchanges/${EXCHANGE_ID}`);
  });
});
