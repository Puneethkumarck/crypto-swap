import { act, fireEvent, render, screen, within } from "@testing-library/react";

import type { Asset, Exchange } from "@/api/guest-api";
import { EXCHANGE_ID } from "@/test/fake-exchange-service";

import { COPIED, COPY_BY_HAND } from "./CopyButton";
import {
  DEADLINE_PASSED,
  DepositInstructions,
  OFFICIAL_SITE,
  THIS_EXCHANGE_ONLY,
  timeLeft,
} from "./DepositInstructions";
import { qrMatrix } from "./qr-code";
import { qrPath } from "./QrCode";

const ASSETS: Asset[] = [
  { code: "BTC", network: "BITCOIN", decimals: 8 },
  { code: "ETH", network: "ETHEREUM", decimals: 18 },
  { code: "USDT", network: "ETHEREUM", decimals: 6 },
];
const EXCHANGE: Exchange = {
  exchangeId: EXCHANGE_ID,
  status: "WAITING",
  pair: { send: "BTC", receive: "ETH" },
  side: "SEND",
  sendAmount: { value: "0.5", asset: "BTC" },
  receiveAmount: { value: "9.93905", asset: "ETH" },
  depositAddress: "bc1qdeposit",
  depositDeadline: "2026-12-03T10:00:00Z",
};
const DEADLINE = Date.parse(EXCHANGE.depositDeadline);
const TWO_HOURS_FIVE_MINUTES_NINE_SECONDS = (2 * 3600 + 5 * 60 + 9) * 1000;

describe("DepositInstructions", () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  function show(exchange: Exchange = EXCHANGE, now = () => DEADLINE - TWO_HOURS_FIVE_MINUTES_NINE_SECONDS) {
    render(<DepositInstructions exchange={exchange} assets={ASSETS} now={now} />);
  }

  const detail = (term: string) => {
    const dt = screen.getByText(term, { selector: "dt" });
    return dt.nextElementSibling as HTMLElement;
  };

  it("shows the amount, coin, network and Deposit Address from the answer", () => {
    show();

    expect(detail("Amount to send")).toHaveTextContent("0.5 BTC");
    expect(detail("Coin")).toHaveTextContent("BTC");
    expect(detail("Network")).toHaveTextContent("Bitcoin");
    expect(detail("Deposit Address")).toHaveTextContent("bc1qdeposit");
    expect(detail("You will probably receive")).toHaveTextContent("9.93905 ETH");
  });

  it("names the token standard of a token's network", () => {
    show({ ...EXCHANGE, sendAmount: { value: "100", asset: "USDT" }, pair: { send: "USDT", receive: "BTC" } });

    expect(detail("Network")).toHaveTextContent("Ethereum (ERC-20)");
  });

  it("shows the Deposit Address as a QR code", () => {
    show();

    const code = screen.getByRole("img", { name: "QR code of the Deposit Address bc1qdeposit" });
    expect(code.querySelector("path")?.getAttribute("d")).toBe(qrPath(qrMatrix("bc1qdeposit")));
  });

  it("copies the Deposit Address and the amount", async () => {
    const writeText = vi.fn(() => Promise.resolve());
    vi.stubGlobal("navigator", { ...navigator, clipboard: { writeText } });
    show();

    fireEvent.click(within(detail("Deposit Address")).getByRole("button", { name: "Copy address" }));
    fireEvent.click(within(detail("Amount to send")).getByRole("button", { name: "Copy amount" }));

    expect(await within(detail("Deposit Address")).findByRole("button", { name: COPIED })).toBeInTheDocument();
    expect(writeText.mock.calls).toEqual([["bc1qdeposit"], ["0.5"]]);
  });

  it("says to copy by hand when the browser has no clipboard", async () => {
    vi.stubGlobal("navigator", { ...navigator, clipboard: undefined });
    show();

    fireEvent.click(screen.getByRole("button", { name: "Copy address" }));

    expect(await screen.findByRole("button", { name: COPY_BY_HAND })).toBeInTheDocument();
  });

  it("counts down the time left to send each second", () => {
    vi.useFakeTimers();
    let now = DEADLINE - TWO_HOURS_FIVE_MINUTES_NINE_SECONDS;
    show(EXCHANGE, () => now);
    expect(screen.getByRole("timer")).toHaveTextContent("2:05:09");

    act(() => {
      now += 1000;
      vi.advanceTimersByTime(1000);
    });

    expect(screen.getByRole("timer")).toHaveTextContent("2:05:08");
  });

  it("says the time to send has passed after the deadline", () => {
    show(EXCHANGE, () => DEADLINE + 1);

    expect(screen.queryByRole("timer")).not.toBeInTheDocument();
    expect(screen.getByRole("alert")).toHaveTextContent(DEADLINE_PASSED);
  });

  it("warns that the address is for this Exchange only, which network to use, and to check the site", () => {
    show();

    expect(screen.getByText(THIS_EXCHANGE_ONLY)).toBeInTheDocument();
    expect(screen.getByText(/Send your deposit only on the network shown/)).toBeInTheDocument();
    expect(screen.getByText(OFFICIAL_SITE)).toBeInTheDocument();
  });

  it.each([
    [1, "0:00:01"],
    [1000, "0:00:01"],
    [59_001, "0:01:00"],
    [3_600_000, "1:00:00"],
    [25 * 3_600_000, "25:00:00"],
  ])("writes %i ms left as %s", (milliseconds, text) => {
    expect(timeLeft(milliseconds)).toBe(text);
  });
});
