import { render, screen } from "@testing-library/react";
import { readFileSync } from "node:fs";
import { join } from "node:path";

import { EXCHANGE_ID, exchangeBody, EXCHANGES, fakeExchangeService } from "@/test/fake-exchange-service";

import { ExchangeStatus } from "./ExchangeStatus";

// jsdom lays nothing out, so the 360-pixel rule is held by the stylesheet: the block that holds the Exchange ID
// and the Deposit Address breaks long strings anywhere. Vitest runs from the website directory.
const STYLESHEET = readFileSync(join(process.cwd(), "src/app/globals.css"), "utf8");

describe("status page width", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("lets the status block break long strings anywhere", () => {
    expect(STYLESHEET).toMatch(/\.exchange-status \{[^}]*overflow-wrap: anywhere;/);
  });

  it("puts the Exchange ID and the Deposit Address inside that block", async () => {
    const service = fakeExchangeService();
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));
    vi.stubGlobal("fetch", service.fetch);

    render(<ExchangeStatus exchangeId={EXCHANGE_ID} />);

    const address = await screen.findByText("bc1q-deposit");
    expect(address.closest(".exchange-status")).not.toBeNull();
    expect(screen.getByText(EXCHANGE_ID).closest(".exchange-status")).not.toBeNull();
  });
});
