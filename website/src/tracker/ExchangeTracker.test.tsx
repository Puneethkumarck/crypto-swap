import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { readFileSync } from "node:fs";
import { join } from "node:path";

import { STORAGE_KEY } from "@/exchange/exchange-store";
import { EXCHANGE_ID, exchangeBody, fakeExchangeService } from "@/test/fake-exchange-service";

import { ExchangeTracker } from "./ExchangeTracker";

const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const OTHER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
const NOT_AN_ID = "This is not an Exchange ID. Enter the Exchange ID, or paste the private link you saved.";
const NOTHING_KEPT = "No Exchange was created in this browser.";
const STORAGE_REFUSED = "This browser does not let crypto-swap list the Exchanges created in it.";
// jsdom lays nothing out, so the 360-pixel rule is held by the stylesheet. Vitest runs from the website directory.
const STYLESHEET = readFileSync(join(process.cwd(), "src/app/globals.css"), "utf8");

describe("ExchangeTracker", () => {
  let service: ReturnType<typeof fakeExchangeService>;
  let opened: string[];

  beforeEach(() => {
    service = fakeExchangeService();
    vi.stubGlobal("fetch", service.fetch);
    opened = [];
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    window.localStorage.clear();
  });

  const keep = (kept: Record<string, unknown>) => window.localStorage.setItem(STORAGE_KEY, JSON.stringify(kept));
  const kept = (exchangeId: string, createdAt: string, overrides: Record<string, unknown> = {}) => ({
    exchange: exchangeBody({ exchangeId, ...overrides }),
    actionSecret: SECRET,
    createdAt,
  });

  function showTracker() {
    return render(<ExchangeTracker open={(path) => opened.push(path)} />);
  }

  function submit(entry: string) {
    fireEvent.change(screen.getByLabelText("Exchange ID or private link"), { target: { value: entry } });
    fireEvent.click(screen.getByRole("button", { name: "Open" }));
  }

  describe("opening an Exchange", () => {
    it("opens the status page of an Exchange ID, trimmed of spaces and line breaks", async () => {
      showTracker();

      submit(` ${EXCHANGE_ID}\n`);

      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}`]);
    });

    it("opens a pasted private link on this site with its secret", async () => {
      showTracker();

      submit(`https://crypto-swap.example/exchanges/${EXCHANGE_ID}#secret=${SECRET}`);

      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}#secret=${SECRET}`]);
    });

    it("opens a pasted status page address without a secret", async () => {
      showTracker();

      submit(`https://crypto-swap.example/exchanges/${EXCHANGE_ID}`);

      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}`]);
    });

    it.each([
      ["text", "abc"],
      ["an empty entry", ""],
    ])("refuses %s, keeps it and opens nothing", async (_case, entry) => {
      showTracker();

      submit(entry);

      expect(screen.getByRole("alert")).toHaveTextContent(NOT_AN_ID);
      expect(screen.getByLabelText("Exchange ID or private link")).toHaveValue(entry);
      expect(screen.getByLabelText("Exchange ID or private link")).toHaveAttribute("aria-invalid", "true");
      expect(opened).toEqual([]);
    });

    it("stops refusing once the entry is an Exchange ID", async () => {
      showTracker();
      submit("abc");

      submit(EXCHANGE_ID);

      expect(screen.queryByRole("alert")).not.toBeInTheDocument();
      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}`]);
    });

    it("asks exchange-service nothing", async () => {
      showTracker();

      submit(EXCHANGE_ID);

      expect(service.fetch).not.toHaveBeenCalled();
    });
  });

  describe("the Exchanges created in this browser", () => {
    const listed = () =>
      within(screen.getByRole("list", { name: "Exchanges created in this browser" }))
        .getAllByRole("listitem")
        .map((item) => ({
          text: item.textContent,
          links: within(item)
            .getAllByRole("link")
            .map((link) => [link.textContent, link.getAttribute("href")]),
        }));

    it("lists them newest first with what was sent, the coin to get and the creation time in UTC", async () => {
      keep({
        [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z"),
        [OTHER_ID]: kept(OTHER_ID, "2026-12-02T14:30:00.000Z", {
          send: "USDT",
          receive: "BTC",
          sendAmount: { value: "100", asset: "USDT" },
        }),
      });

      showTracker();

      await screen.findByRole("list", { name: "Exchanges created in this browser" });
      expect(listed()).toEqual([
        {
          text: `${OTHER_ID}100 USDT for BTCCreated 2 December 2026, 14:30 UTC`,
          links: [[OTHER_ID, `/exchanges/${OTHER_ID}`]],
        },
        {
          text: `${EXCHANGE_ID}0.5 BTC for ETHCreated 1 December 2026, 09:05 UTC`,
          links: [[EXCHANGE_ID, `/exchanges/${EXCHANGE_ID}`]],
        },
      ]);
    });

    it("shows no Status and carries no action secret", async () => {
      keep({ [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z") });

      const tracker = showTracker();

      await screen.findByText(EXCHANGE_ID);
      expect(screen.queryByText("Waiting", { exact: false })).not.toBeInTheDocument();
      expect(tracker.container.innerHTML).not.toContain(SECRET);
    });

    it("lists an Exchange another tab of this browser creates while the tracker is open", async () => {
      showTracker();
      await screen.findByText(NOTHING_KEPT);

      act(() => {
        keep({ [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z") });
        window.dispatchEvent(new StorageEvent("storage", { key: STORAGE_KEY }));
      });

      expect(await screen.findByRole("link", { name: EXCHANGE_ID })).toBeInTheDocument();
    });

    it("reads them from browser storage only", async () => {
      keep({ [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z") });

      showTracker();

      await screen.findByText(EXCHANGE_ID);
      expect(service.fetch).not.toHaveBeenCalled();
    });

    it("leaves out an entry it cannot read and lists the others", async () => {
      keep({
        broken: { exchange: { exchangeId: "broken" } },
        [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z"),
      });

      showTracker();

      await screen.findByText(EXCHANGE_ID);
      expect(listed()).toHaveLength(1);
      expect(screen.queryByText("broken", { exact: false })).not.toBeInTheDocument();
    });

    it("says none was created in this browser, and still opens an Exchange ID", async () => {
      showTracker();

      expect(await screen.findByText(NOTHING_KEPT)).toBeInTheDocument();
      submit(EXCHANGE_ID);
      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}`]);
    });

    it("says the browser does not let it list them when storage cannot be read, and still opens an Exchange ID", async () => {
      vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
        throw new DOMException("The operation is insecure.", "SecurityError");
      });

      showTracker();

      expect(await screen.findByText(STORAGE_REFUSED, { exact: false })).toBeInTheDocument();
      submit(EXCHANGE_ID);
      expect(opened).toEqual([`/exchanges/${EXCHANGE_ID}`]);
    });

    it("breaks long Exchange IDs anywhere rather than widen the page", async () => {
      keep({ [EXCHANGE_ID]: kept(EXCHANGE_ID, "2026-12-01T09:05:00.000Z") });

      showTracker();

      expect(STYLESHEET).toMatch(/\.exchange-tracker \{[^}]*overflow-wrap: anywhere;/);
      expect((await screen.findByText(EXCHANGE_ID)).closest(".exchange-tracker")).not.toBeNull();
    });
  });
});
