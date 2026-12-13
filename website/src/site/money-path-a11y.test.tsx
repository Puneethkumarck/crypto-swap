import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import axe from "axe-core";

import { ExchangeFlow } from "@/exchange/ExchangeFlow";
import { STORAGE_KEY } from "@/exchange/exchange-store";
import { ExchangeStatus } from "@/exchange-status/ExchangeStatus";
import { EXCHANGE_ID, EXCHANGES, estimateBody, exchangeBody, fakeExchangeService } from "@/test/fake-exchange-service";
import { ExchangeTracker } from "@/tracker/ExchangeTracker";

// axe on the money path: labels, roles and accessible names, against WCAG 2.0 to 2.2 A and AA. jsdom lays nothing
// out, so axe cannot measure colour contrast here; design-tokens.test.ts checks it from the tokens instead.
const WCAG_AA = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function violations(container: HTMLElement) {
  const results = await axe.run(container, { runOnly: { type: "tag", values: WCAG_AA } });
  return results.violations.map(
    (violation) => `${violation.id}: ${violation.nodes.map((node) => node.html).join(", ")}`,
  );
}

describe("money path accessibility", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    service.on("/v1/guest/estimates", () => ({
      status: 200,
      body: estimateBody("BTC", "ETH", "SEND", "0.5", "9.93905"),
    }));
    vi.stubGlobal("fetch", service.fetch);
    // axe probes a canvas for icon ligatures; jsdom has none and says so on every call.
    vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    window.localStorage.clear();
  });

  it("finds no violation on the exchange form", async () => {
    const { container } = render(<ExchangeFlow debounceMs={0} />);
    await screen.findByRole("form", { name: "Exchange" });

    expect(await violations(container)).toEqual([]);
  });

  it("finds no violation on the review", async () => {
    const { container } = render(<ExchangeFlow debounceMs={0} />);
    await screen.findByRole("form", { name: "Exchange" });
    const field = (name: string) => screen.getByRole<HTMLInputElement>("textbox", { name });
    fireEvent.change(field("Amount to send"), { target: { value: "0.5" } });
    await waitFor(() => expect(field("Amount to get").value).toBe("9.93905"));
    fireEvent.change(field("Recipient Address"), { target: { value: "0xRecipient" } });
    fireEvent.click(screen.getByRole("button", { name: "Review" }));
    await screen.findByRole("region", { name: "Review your Exchange" });

    expect(await violations(container)).toEqual([]);
  });

  it("finds no violation on the status page with the deposit instructions", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));
    const { container } = render(<ExchangeStatus exchangeId={EXCHANGE_ID} />);
    await screen.findByRole("region", { name: "Send your deposit" });

    expect(await violations(container)).toEqual([]);
  });

  it("finds no violation on the tracker with a kept Exchange", async () => {
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        [EXCHANGE_ID]: { exchange: exchangeBody(), actionSecret: "a".repeat(43), createdAt: "2026-12-01T10:00:00Z" },
      }),
    );
    const { container } = render(<ExchangeTracker open={() => undefined} />);
    await screen.findByText(EXCHANGE_ID);

    expect(await violations(container)).toEqual([]);
  });

  it("cannot measure colour contrast under jsdom, so it never passes it", async () => {
    const { container } = render(<p style={{ color: "#777777", background: "#7a7a7a" }}>Hard to read</p>);

    const results = await axe.run(container, { runOnly: { type: "rule", values: ["color-contrast"] } });

    expect(results.violations).toEqual([]);
    expect(results.passes).toEqual([]);
    expect(results.incomplete.map((result) => result.id)).toEqual(["color-contrast"]);
  });
});
