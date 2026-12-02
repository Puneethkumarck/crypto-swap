import { render, screen } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";

import { EXCHANGE_ID, exchangeBody, EXCHANGES, fakeExchangeService } from "@/test/fake-exchange-service";

import ExchangeStatusPage from "./page";

describe("ExchangeStatusPage", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  const openPage = (exchangeId: string) => ExchangeStatusPage({ params: Promise.resolve({ exchangeId }) });

  it("calls exchange-service only from the browser, never while the server renders the page", async () => {
    const html = renderToStaticMarkup(await openPage(EXCHANGE_ID));

    expect(html).toContain("Loading this Exchange…");
    expect(service.fetch).not.toHaveBeenCalled();
  });

  it("shows the Exchange its URL names", async () => {
    render(await openPage(EXCHANGE_ID));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Your Exchange");
    expect(await screen.findByText(EXCHANGE_ID)).toBeInTheDocument();
    expect(service.exchangeReads().map((url) => url.pathname)).toEqual([`${EXCHANGES}${EXCHANGE_ID}`]);
  });
});
