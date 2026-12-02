import { render, screen } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";

import { STORAGE_KEY } from "@/exchange/exchange-store";
import { EXCHANGE_ID, exchangeBody, EXCHANGES, fakeExchangeService } from "@/test/fake-exchange-service";

import ExchangeStatusPage from "./page";

const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const KEPT_SECRET = "B".repeat(43);

describe("ExchangeStatusPage", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    window.localStorage.clear();
    window.history.replaceState(null, "", "/");
  });

  const openPage = (exchangeId: string) => ExchangeStatusPage({ params: Promise.resolve({ exchangeId }) });

  it("calls exchange-service only from the browser, never while the server renders the page", async () => {
    const html = renderToStaticMarkup(await openPage(EXCHANGE_ID));

    expect(html).toContain("Loading this Exchange…");
    expect(service.fetch).not.toHaveBeenCalled();
  });

  it("renders no action secret on the server, from the link or from this browser", async () => {
    window.history.replaceState(null, "", `/exchanges/${EXCHANGE_ID}#secret=${SECRET}`);
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        [EXCHANGE_ID]: { exchange: exchangeBody(), actionSecret: KEPT_SECRET, createdAt: "2026-12-02T10:00:00.000Z" },
      }),
    );

    const html = renderToStaticMarkup(await openPage(EXCHANGE_ID));

    expect(html).toContain("Loading this Exchange…");
    expect(html).not.toContain(SECRET);
    expect(html).not.toContain(KEPT_SECRET);
  });

  it("shows the Exchange its URL names", async () => {
    render(await openPage(EXCHANGE_ID));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Your Exchange");
    expect(await screen.findByText(EXCHANGE_ID)).toBeInTheDocument();
    expect(service.exchangeReads().map((url) => url.pathname)).toEqual([`${EXCHANGES}${EXCHANGE_ID}`]);
  });
});
