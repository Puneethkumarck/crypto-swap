import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { renderToStaticMarkup } from "react-dom/server";

import { SUPPORT_EMAIL } from "@/support/support-email";
import { supportMailto } from "@/support/support-mailto";

import { STORAGE_KEY } from "@/exchange/exchange-store";
import {
  apiError,
  APPROVAL,
  awaitingApprovalBody,
  depositBody,
  EXCHANGE_ID,
  exchangeBody,
  EXCHANGES,
  fakeExchangeService,
  type FakeAnswer,
  REFUND_ADDRESS,
  refundPendingBody,
} from "@/test/fake-exchange-service";

import { ExchangeStatus } from "./ExchangeStatus";

const ESTIMATE_NOTICE = "The Estimate is not a guarantee.";
const READ_ONLY_NOTICE =
  "To act on this Exchange, open the private link you saved when you created it, or the link in our email.";
const CAN_ACT_NOTICE = "You can act on this Exchange here when it asks for your answer";
const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
const OTHER_SECRET = "B".repeat(43);
const DETECTION_NOTICE = "Detection can take a few minutes after you send";
const CONFIRMATIONS_NOTICE = "The Exchange moves on once your deposit has the confirmations it needs.";
const EXPIRED_NOTICE = "No deposit arrived before the deadline, so this Exchange has expired.";
const NEW_EXCHANGE = "Start a new Exchange";
const NOT_FOUND = "No Exchange was found for this Exchange ID.";
const STALE = "The Status could not be refreshed just now. This page keeps trying.";
// Long enough that a test ends before a second read unless it asks for one.
const NO_SECOND_READ = 60_000;

describe("ExchangeStatus", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    window.localStorage.clear();
    window.history.replaceState(null, "", "/");
  });

  // The page's URL carries this fragment when it opens.
  const openedAt = (fragment: string) => window.history.replaceState(null, "", `/exchanges/${EXCHANGE_ID}${fragment}`);

  // This browser created the Exchange and kept this secret for it.
  const keep = (exchangeId: string, actionSecret: string) =>
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        [exchangeId]: { exchange: exchangeBody({ exchangeId }), actionSecret, createdAt: "2026-12-02T10:00:00.000Z" },
      }),
    );

  // Each read takes the next answer; the last one repeats.
  function answers(...sequence: FakeAnswer[]) {
    let next = 0;
    service.on(EXCHANGES, () => sequence[Math.min(next++, sequence.length - 1)] as FakeAnswer);
  }

  const exchange = (overrides: Record<string, unknown> = {}): FakeAnswer => ({
    status: 200,
    body: exchangeBody(overrides),
  });

  function open(exchangeId = EXCHANGE_ID, pollMs = NO_SECOND_READ) {
    return render(<ExchangeStatus exchangeId={exchangeId} pollMs={pollMs} />);
  }

  const detail = (term: string) => screen.getByText(term, { selector: "dt" }).nextElementSibling?.textContent;

  describe("an Exchange that exists", () => {
    it("asks exchange-service for the Exchange the page was opened with", async () => {
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(service.exchangeReads().map((url) => url.pathname)).toEqual([`${EXCHANGES}${EXCHANGE_ID}`]);
    });

    it("shows the Exchange ID, its Status and the amounts with the Estimate notice", async () => {
      answers(exchange({ status: "CONFIRMING" }));

      open();

      await screen.findByText("Confirming");
      expect(detail("Exchange ID")).toBe(EXCHANGE_ID);
      expect(detail("Status")).toBe("Confirming");
      expect(detail("You send")).toBe("0.5 BTC");
      expect(detail("You get (Estimate)")).toBe("9.93905 ETH");
      expect(screen.getByText(ESTIMATE_NOTICE, { exact: false })).toBeInTheDocument();
    });

    it("names the Status as the Guest knows it", async () => {
      answers(exchange({ status: "AWAITING_APPROVAL" }));

      open();

      expect(await screen.findByText("Awaiting Approval")).toBeInTheDocument();
    });

    it("shows a Status it does not know as exchange-service names it", async () => {
      answers(exchange({ status: "ON_HOLD" }));

      open();

      await screen.findByText("ON_HOLD");
      expect(detail("You send")).toBe("0.5 BTC");
    });

    it("says it is loading until the first answer arrives", () => {
      answers(exchange());

      open();

      expect(screen.getByText("Loading this Exchange…")).toBeInTheDocument();
    });
  });

  describe("Waiting", () => {
    it("shows the deposit instructions with the network and the deadline in UTC", async () => {
      answers(exchange());

      open();

      await screen.findByText("bc1q-deposit");
      expect(detail("Amount to send")).toBe("0.5 BTC");
      expect(detail("Network")).toBe("BTC on Bitcoin");
      expect(detail("Deposit Address")).toBe("bc1q-deposit");
      expect(detail("Send by")).toBe("3 December 2026, 14:05 UTC");
      expect(screen.getByText("3 December 2026, 14:05 UTC")).toHaveAttribute("dateTime", "2026-12-03T14:05:00Z");
      expect(screen.getByText(DETECTION_NOTICE, { exact: false })).toBeInTheDocument();
    });

    it("names a token's network by its standard", async () => {
      answers(
        exchange({
          send: "USDT",
          receive: "BTC",
          sendAmount: { value: "500", asset: "USDT" },
          receiveAmount: { value: "0.0049", asset: "BTC" },
          depositAddress: "0x52908400098527886E0F7030069857D2E4169EE7",
        }),
      );

      open();

      await screen.findByText("0x52908400098527886E0F7030069857D2E4169EE7");
      expect(detail("Amount to send")).toBe("500 USDT");
      expect(detail("Network")).toBe("USDT on ERC-20");
    });

    it("shows no Deposit Address when the network cannot be named", async () => {
      service.on("/v1/guest/assets", () => apiError(503, "CSW-EXC-0012", "Service Unavailable"));
      answers(exchange());

      open();

      expect(
        await screen.findByText("The deposit instructions cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
      expect(detail("Status")).toBe("Waiting");
      expect(screen.queryByText("bc1q-deposit")).not.toBeInTheDocument();
      expect(screen.queryByText("Deposit Address")).not.toBeInTheDocument();
    });

    it("shows no Deposit Address when the Assets do not list the coin to send", async () => {
      service.on("/v1/guest/assets", () => ({
        status: 200,
        body: [{ asset: "ETH", network: "ETHEREUM", decimals: 18 }],
      }));
      answers(exchange());

      open();

      await screen.findByText("The deposit instructions cannot be shown right now. This page keeps trying.");
      expect(screen.queryByText("bc1q-deposit")).not.toBeInTheDocument();
    });
  });

  describe("Confirming", () => {
    const confirming = (deposit: Record<string, unknown>, overrides: Record<string, unknown> = {}) =>
      exchange({ status: "CONFIRMING", deposit: depositBody(deposit), ...overrides });

    it("shows the amount received, the transaction linked to its explorer and the confirmations reached and needed", async () => {
      answers(confirming({ confirmations: 3, requiredConfirmations: 12 }));

      open();

      const transaction = await screen.findByRole("link", { name: "9f2c" });
      expect(transaction).toHaveAttribute("href", "https://mempool.space/tx/9f2c");
      expect(transaction).toHaveAttribute("target", "_blank");
      expect(transaction).toHaveAttribute("rel", "noopener noreferrer");
      expect(detail("Amount received")).toBe("0.5 BTC");
      expect(detail("Confirmations")).toBe("3 of 12");
      expect(screen.getByText(CONFIRMATIONS_NOTICE, { exact: false })).toBeInTheDocument();
      expect(detail("Status")).toBe("Confirming");
    });

    it("shows the confirmations reached while the Exchange is still Confirming", async () => {
      answers(confirming({ confirmations: 12, requiredConfirmations: 12 }));

      open();

      await screen.findByRole("link", { name: "9f2c" });
      expect(detail("Confirmations")).toBe("12 of 12");
      expect(detail("Status")).toBe("Confirming");
    });

    it("links a token deposit to the explorer of its network", async () => {
      answers(
        confirming(
          { transactionHash: "0xab12", amount: { value: "500", asset: "USDT" } },
          { send: "USDT", receive: "BTC", sendAmount: { value: "500", asset: "USDT" } },
        ),
      );

      open();

      expect(await screen.findByRole("link", { name: "0xab12" })).toHaveAttribute(
        "href",
        "https://etherscan.io/tx/0xab12",
      );
      expect(detail("Amount received")).toBe("500 USDT");
    });

    it("shows the Status and no confirmations when exchange-service answers no deposit", async () => {
      answers(exchange({ status: "CONFIRMING" }));

      open();

      await screen.findByText("Confirming");
      expect(screen.queryByText("Confirmations")).not.toBeInTheDocument();
      expect(screen.queryByText("Amount received")).not.toBeInTheDocument();
    });

    it("shows the transaction without a link until the Assets name its network", async () => {
      service.on("/v1/guest/assets", () => new Promise<FakeAnswer>(() => {}));
      answers(confirming({}));

      open();

      expect(await screen.findByText("9f2c")).toBeInTheDocument();
      expect(screen.queryByRole("link", { name: "9f2c" })).not.toBeInTheDocument();
      expect(detail("Confirmations")).toBe("1 of 2");
    });

    it.each(["EXCHANGING", "FINISHED"])("shows the deposit without its confirmations in %s", async (status) => {
      answers(confirming({ confirmations: 2, requiredConfirmations: 2 }, { status }));

      open();

      await screen.findByRole("link", { name: "9f2c" });
      expect(detail("Amount received")).toBe("0.5 BTC");
      expect(screen.queryByText("Confirmations")).not.toBeInTheDocument();
      expect(screen.queryByText(CONFIRMATIONS_NOTICE, { exact: false })).not.toBeInTheDocument();
    });
  });

  describe("Finished", () => {
    const finished = (payout: Record<string, unknown>, overrides: Record<string, unknown> = {}) =>
      exchange({
        status: "FINISHED",
        deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }),
        payout: { transactionHash: "0xabc", amount: { value: "1490.256125", asset: "USDT" }, ...payout },
        receive: "USDT",
        receiveAmount: { value: "1491", asset: "USDT" },
        ...overrides,
      });

    it("shows the amount received beside the Estimate and the payout linked to its explorer", async () => {
      answers(finished({}));

      open();

      const transaction = await screen.findByRole("link", { name: "0xabc" });
      expect(transaction).toHaveAttribute("href", "https://etherscan.io/tx/0xabc");
      expect(transaction).toHaveAttribute("target", "_blank");
      expect(transaction).toHaveAttribute("rel", "noopener noreferrer");
      expect(detail("You received")).toBe("1490.256125 USDT");
      expect(detail("You get (Estimate)")).toBe("1491 USDT");
      expect(detail("Status")).toBe("Finished");
    });

    it("links a Bitcoin payout to the Bitcoin explorer", async () => {
      answers(
        finished(
          { transactionHash: "4a5e", amount: { value: "0.0049", asset: "BTC" } },
          { send: "ETH", receive: "BTC", sendAmount: { value: "0.1", asset: "ETH" } },
        ),
      );

      open();

      expect(await screen.findByRole("link", { name: "4a5e" })).toHaveAttribute(
        "href",
        "https://mempool.space/tx/4a5e",
      );
      expect(detail("You received")).toBe("0.0049 BTC");
    });

    it("shows the payout without a link until the Assets name its network", async () => {
      service.on("/v1/guest/assets", () => new Promise<FakeAnswer>(() => {}));
      answers(finished({}));

      open();

      expect(await screen.findByText("0xabc")).toBeInTheDocument();
      expect(screen.queryByRole("link", { name: "0xabc" })).not.toBeInTheDocument();
      expect(detail("You received")).toBe("1490.256125 USDT");
    });

    it.each(["SENDING", "EXCHANGING"])("shows no payout in %s", async (status) => {
      answers(exchange({ status, deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }) }));

      open();

      await screen.findByRole("link", { name: "9f2c" });
      expect(screen.queryByText("You received")).not.toBeInTheDocument();
      expect(screen.queryByText("Your payout")).not.toBeInTheDocument();
    });

    it("says the Exchange cannot be shown when the payout cannot be read", async () => {
      answers(finished({ transactionHash: undefined }));

      open();

      expect(await screen.findByText("This Exchange cannot be shown right now. This page keeps trying.")).toBeVisible();
    });
  });

  describe("Failed and Refunded", () => {
    const OUTSIDE_LIMITS = "The amount received was outside this pair's minimum and maximum";
    const FEES_NOTE = "Network fees are deducted from a refund, and no Margin is taken.";
    const CANNOT_COMPLETE = "This Exchange cannot be completed.";
    const failed = (refund: Record<string, unknown> | undefined, overrides: Record<string, unknown> = {}) =>
      exchange({
        status: "FAILED",
        deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }),
        failedReason: "AMOUNT_OUTSIDE_LIMITS",
        refund,
        ...overrides,
      });
    const refunded = (refund: Record<string, unknown>, overrides: Record<string, unknown> = {}) =>
      failed(
        { state: "REFUNDED", amount: { value: "0.4999", asset: "BTC" }, transactionHash: "abc", ...refund },
        { status: "REFUNDED", ...overrides },
      );

    it("says why the Exchange cannot complete, the amount being returned and that fees are deducted", async () => {
      answers(failed({ state: "REFUNDING", amount: { value: "0.4999", asset: "BTC" } }));

      open();

      await screen.findByText("This Exchange cannot complete");
      expect(detail("Status")).toBe("Failed");
      expect(screen.getByText(OUTSIDE_LIMITS, { exact: false })).toBeInTheDocument();
      expect(screen.getByText("0.4999 BTC is being returned to your Refund Address.", { exact: false })).toBeVisible();
      expect(screen.getByText(FEES_NOTE, { exact: false })).toBeVisible();
    });

    it.each([
      ["ESTIMATE_DECLINED", "You declined the new Estimate, so this Exchange cannot be completed."],
      ["APPROVAL_TIMED_OUT", "No answer to the new Estimate came in time, so this Exchange cannot be completed."],
      [
        "REVIEW_REFUSED",
        "After a review, this deposit cannot be exchanged and is returned, so this Exchange cannot be completed.",
      ],
    ])("says why the Exchange cannot complete when its reason is %s", async (failedReason, text) => {
      answers(failed({ state: "LATER" }, { failedReason }));

      open();

      expect(await screen.findByText(text)).toBeVisible();
      expect(screen.queryByText(CANNOT_COMPLETE)).not.toBeInTheDocument();
    });

    it("says a review refused the deposit and the amount being returned while the refund is sent", async () => {
      answers(
        failed({ state: "REFUNDING", amount: { value: "0.4999", asset: "BTC" } }, { failedReason: "REVIEW_REFUSED" }),
      );

      open();

      await screen.findByText("This Exchange cannot complete");
      expect(detail("Status")).toBe("Failed");
      expect(
        screen.getByText(
          "After a review, this deposit cannot be exchanged and is returned, so this Exchange cannot be completed.",
        ),
      ).toBeVisible();
      expect(screen.getByText("0.4999 BTC is being returned to your Refund Address.", { exact: false })).toBeVisible();
    });

    it("says the exchange could not be completed and the amount being returned from the Venue", async () => {
      answers(
        failed({ state: "REFUNDING", amount: { value: "0.5", asset: "BTC" } }, { failedReason: "EXCHANGE_FAILED" }),
      );

      open();

      await screen.findByText("This Exchange cannot complete");
      expect(screen.getByText("The exchange could not be completed, so your deposit is returned.")).toBeVisible();
      expect(screen.getByText("0.5 BTC is being returned to your Refund Address.", { exact: false })).toBeVisible();
    });

    it("says nothing can be refunded and shows no amount when the deposit is smaller than the fee", async () => {
      answers(failed({ state: "NOTHING_TO_REFUND" }));

      open();

      expect(await screen.findByText("so nothing can be refunded", { exact: false })).toBeVisible();
      expect(screen.queryByText("Refunded")).not.toBeInTheDocument();
      expect(screen.queryByText(FEES_NOTE, { exact: false })).not.toBeInTheDocument();
    });

    it("shows the Refund Pending section and not the Failed one for an Exchange with no Refund Address", async () => {
      answers({ status: 200, body: refundPendingBody("NO_REFUND_ADDRESS") });

      open();

      expect(await screen.findByText("Claim your refund")).toBeVisible();
      expect(screen.queryByText("This Exchange cannot complete")).not.toBeInTheDocument();
      expect(screen.queryByText("No Refund Address is on file", { exact: false })).not.toBeInTheDocument();
    });

    it.each([
      ["a reason and state it does not know", { failedReason: "SOMETHING_ELSE", refund: { state: "LATER" } }],
      ["no reason and no refund", { failedReason: undefined, refund: undefined }],
    ])("says the Exchange cannot complete for %s", async (_, overrides) => {
      answers(failed(undefined, overrides));

      open();

      expect(await screen.findByText(CANNOT_COMPLETE)).toBeVisible();
      expect(screen.queryByText(FEES_NOTE, { exact: false })).not.toBeInTheDocument();
    });

    it("shows no failure reason and no refund note in Exchanging", async () => {
      answers(exchange({ status: "EXCHANGING", deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }) }));

      open();

      await screen.findByRole("link", { name: "9f2c" });
      expect(screen.queryByText("This Exchange cannot complete")).not.toBeInTheDocument();
      expect(screen.queryByText("Your refund")).not.toBeInTheDocument();
    });

    it("shows a BTC refund's amount and hash linked to the Bitcoin explorer once Refunded", async () => {
      answers(refunded({}));

      open();

      expect(await screen.findByRole("link", { name: "abc" })).toHaveAttribute("href", "https://mempool.space/tx/abc");
      expect(detail("Status")).toBe("Refunded");
      expect(detail("Refunded")).toBe("0.4999 BTC");
      expect(screen.getByText("Network fees were deducted, and no Margin was taken.", { exact: false })).toBeVisible();
    });

    it("shows no failure reason once Refunded", async () => {
      answers(refunded({}));

      open();

      await screen.findByText("Your refund");
      expect(screen.queryByText(OUTSIDE_LIMITS, { exact: false })).not.toBeInTheDocument();
      expect(screen.queryByText(CANNOT_COMPLETE)).not.toBeInTheDocument();
    });

    it("links a USDT refund to the Ethereum explorer", async () => {
      answers(
        refunded(
          { amount: { value: "50", asset: "USDT" }, transactionHash: "0xdef" },
          { send: "USDT", receive: "ETH", sendAmount: { value: "50", asset: "USDT" } },
        ),
      );

      open();

      const transaction = await screen.findByRole("link", { name: "0xdef" });
      expect(transaction).toHaveAttribute("href", "https://etherscan.io/tx/0xdef");
      expect(transaction).toHaveAttribute("target", "_blank");
      expect(transaction).toHaveAttribute("rel", "noopener noreferrer");
    });

    it("shows the refund's hash without a link until the Assets name its network", async () => {
      service.on("/v1/guest/assets", () => new Promise<FakeAnswer>(() => {}));
      answers(refunded({}));

      open();

      expect(await screen.findByText("abc")).toBeInTheDocument();
      expect(screen.queryByRole("link", { name: "abc" })).not.toBeInTheDocument();
    });
  });

  describe("Refund Pending", () => {
    const OUTSIDE_LIMITS = "The amount received was outside this pair's minimum and maximum";
    const FEES_NOTE = "Network fees are deducted from a refund, and no Margin is taken.";
    const RECEIVED = "Your Refund Address was received, and your refund is being sent.";
    const NEEDS_LINK =
      "To give a Refund Address, open the private link you saved when you created this Exchange, or the link in our " +
      "email.";
    const FIELD = "Your Refund Address (BTC on Bitcoin)";
    const BUTTON = "Send Refund Address";

    const pending = (state = "NO_REFUND_ADDRESS") => answers({ status: 200, body: refundPendingBody(state) });
    const field = () => screen.getByLabelText<HTMLInputElement>(FIELD);
    const submit = (address: string) => {
      fireEvent.change(field(), { target: { value: address } });
      fireEvent.click(screen.getByRole("button", { name: BUTTON }));
    };

    it("says why, notes the fees and asks for a Refund Address on the network of the Asset sent", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();

      open();

      expect(await screen.findByLabelText(FIELD)).toBeVisible();
      expect(detail("Status")).toBe("Refund Pending");
      expect(screen.getByText(OUTSIDE_LIMITS, { exact: false })).toBeVisible();
      expect(screen.getByText(FEES_NOTE)).toBeVisible();
      expect(screen.getByRole("button", { name: BUTTON })).toBeEnabled();
    });

    it("says the Guest declined the new Estimate and the refund is being sent, with no claim and no form", async () => {
      openedAt(`#secret=${SECRET}`);
      answers({
        status: 200,
        body: refundPendingBody("REFUNDING", {
          failedReason: "ESTIMATE_DECLINED",
          refund: { state: "REFUNDING", amount: { value: "0.4999", asset: "BTC" } },
        }),
      });

      open();

      expect(
        await screen.findByText("You declined the new Estimate, so this Exchange cannot be completed."),
      ).toBeVisible();
      expect(screen.getByRole("heading", { level: 2, name: "Your refund" })).toBeVisible();
      expect(screen.getByText("Your refund is being sent to your Refund Address.")).toBeVisible();
      expect(screen.queryByText("Claim your refund")).not.toBeInTheDocument();
      expect(screen.queryByText(RECEIVED)).not.toBeInTheDocument();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("says no answer to the new Estimate came in time and asks for a Refund Address", async () => {
      openedAt(`#secret=${SECRET}`);
      answers({ status: 200, body: refundPendingBody("NO_REFUND_ADDRESS", { failedReason: "APPROVAL_TIMED_OUT" }) });

      open();

      expect(await screen.findByLabelText(FIELD)).toBeVisible();
      expect(
        screen.getByText("No answer to the new Estimate came in time, so this Exchange cannot be completed."),
      ).toBeVisible();
    });

    it("says a held Refund Address is being checked and shows no form", async () => {
      openedAt(`#secret=${SECRET}`);
      answers({ status: 200, body: refundPendingBody("ADDRESS_HELD", { failedReason: "EXCHANGE_FAILED" }) });

      open();

      expect(
        await screen.findByText("Your Refund Address was received and is being checked before your refund is sent."),
      ).toBeVisible();
      expect(screen.getByText("The exchange could not be completed, so your deposit is returned.")).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
      expect(screen.queryByText(RECEIVED)).not.toBeInTheDocument();
    });

    it("says a review refused the deposit and asks for a Refund Address", async () => {
      openedAt(`#secret=${SECRET}`);
      answers({ status: 200, body: refundPendingBody("NO_REFUND_ADDRESS", { failedReason: "REVIEW_REFUSED" }) });

      open();

      expect(await screen.findByLabelText(FIELD)).toBeVisible();
      expect(
        screen.getByText(
          "After a review, this deposit cannot be exchanged and is returned, so this Exchange cannot be completed.",
        ),
      ).toBeVisible();
    });

    it("shows no form without the action secret and says the saved link or our email is needed", async () => {
      pending();

      open();

      expect(await screen.findByText(NEEDS_LINK)).toBeVisible();
      expect(screen.getByText(OUTSIDE_LIMITS, { exact: false })).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it("says the address was received and shows no form once the refund is under way", async () => {
      openedAt(`#secret=${SECRET}`);
      pending("REFUNDING");

      open();

      expect(await screen.findByText(RECEIVED)).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("sends the trimmed address with the action secret and shows the Exchange answered", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      open();
      await screen.findByLabelText(FIELD);

      submit("  bc1qrefund  ");

      expect(await screen.findByText(RECEIVED)).toBeVisible();
      expect(service.callsTo(REFUND_ADDRESS).map((call) => [call.method, call.body])).toEqual([
        ["POST", { refundAddress: "bc1qrefund", actionSecret: SECRET }],
      ]);
    });

    it("sends the same Idempotency-Key again for the same address and a new one for another", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () => apiError(503, "CSW-EXC-0020", "Service Unavailable"));
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");
      await waitFor(() => expect(service.callsTo(REFUND_ADDRESS)).toHaveLength(1));
      await waitFor(() => expect(screen.getByRole("button", { name: BUTTON })).toBeEnabled());
      submit(" bc1qrefund ");
      await waitFor(() => expect(service.callsTo(REFUND_ADDRESS)).toHaveLength(2));
      await waitFor(() => expect(screen.getByRole("button", { name: BUTTON })).toBeEnabled());
      submit("bc1qother");
      await waitFor(() => expect(service.callsTo(REFUND_ADDRESS)).toHaveLength(3));

      const [first, retry, other] = service.callsTo(REFUND_ADDRESS).map((call) => call.headers.get("Idempotency-Key"));
      expect(first).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
      expect(retry).toBe(first);
      expect(other).not.toBe(first);
    });

    it("takes no more than the 128 characters exchange-service takes", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();

      open();

      expect(await screen.findByLabelText(FIELD)).toHaveAttribute("maxLength", "128");
    });

    it("asks the Guest to check the address and keeps it when exchange-service refuses the request", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () =>
        apiError(400, "CSW-EXC-0001", "The request is invalid", { refundAddress: ["size must be between 0 and 128"] }),
      );
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "Your Refund Address was not taken. Check it and send it again.",
      );
      expect(field().value).toBe("bc1qrefund");
    });

    it("keeps showing the answer to the address when a read asked before it answers after it", async () => {
      openedAt(`#secret=${SECRET}`);
      let answerTheSecondRead: (answer: FakeAnswer) => void = () => {};
      let reads = 0;
      service.on(EXCHANGES, () => {
        reads += 1;
        if (reads === 1) {
          return { status: 200, body: refundPendingBody("NO_REFUND_ADDRESS") };
        }
        // The second read answers when the test says; later ones never do, so only the second can change the page.
        return new Promise<FakeAnswer>((resolve) => {
          if (reads === 2) {
            answerTheSecondRead = resolve;
          }
        });
      });
      service.on(REFUND_ADDRESS, () => ({ status: 200, body: refundPendingBody("REFUNDING") }));
      open(EXCHANGE_ID, 0);
      await screen.findByLabelText(FIELD);
      await waitFor(() => expect(reads).toBe(2));
      submit("bc1qrefund");
      await screen.findByText(RECEIVED);

      await act(async () => {
        answerTheSecondRead({ status: 200, body: refundPendingBody("NO_REFUND_ADDRESS") });
        await settle();
      });

      expect(screen.getByText(RECEIVED)).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("shows exchange-service's message and keeps the address when screening refuses it", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () =>
        apiError(400, "CSW-EXC-0048", "The Refund Address cannot be used for an Exchange; give another address"),
      );
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qsanctioned");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The Refund Address cannot be used for an Exchange; give another address",
      );
      expect(field().value).toBe("bc1qsanctioned");
    });

    it("shows exchange-service's message and keeps the address when the address is not valid", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () =>
        apiError(400, "CSW-EXC-0016", "The Refund Address is not a valid BTC address: it fails the Bitcoin check"),
      );
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qtypo");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The Refund Address is not a valid BTC address: it fails the Bitcoin check",
      );
      expect(field().value).toBe("bc1qtypo");
      expect(screen.getByRole("button", { name: BUTTON })).toBeEnabled();
    });

    it("says this link cannot act on the Exchange when exchange-service refuses the secret", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () => apiError(403, "CSW-EXC-0030", "The action secret does not allow acting"));
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "This link cannot act on this Exchange. Open the private link you saved when you created it, or the link " +
          "in our email.",
      );
    });

    it("reads the Exchange again when it wants no Refund Address any more", async () => {
      openedAt(`#secret=${SECRET}`);
      answers(
        { status: 200, body: refundPendingBody("NO_REFUND_ADDRESS") },
        {
          status: 200,
          body: refundPendingBody("REFUNDING"),
        },
      );
      service.on(REFUND_ADDRESS, () => apiError(409, "CSW-EXC-0031", "Exchange wants no Refund Address"));
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");

      expect(await screen.findByText(RECEIVED)).toBeVisible();
      expect(service.exchangeReads()).toHaveLength(2);
    });

    it.each([
      ["exchange-service is unavailable", apiError(503, "CSW-EXC-0020", "Service Unavailable")],
      ["no answer arrives", "no answer" as const],
    ])("asks to try again and keeps the address when %s", async (_case, answer) => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () => answer);
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "Your Refund Address could not be sent just now. Try again.",
      );
      expect(field().value).toBe("bc1qrefund");
    });

    it("sends nothing and asks for a Refund Address when the field is blank", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      open();
      await screen.findByLabelText(FIELD);

      submit("   ");

      expect(await screen.findByRole("alert")).toHaveTextContent("Enter your Refund Address.");
      expect(service.callsTo(REFUND_ADDRESS)).toEqual([]);
    });

    it("disables the button while the address is on its way", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      service.on(REFUND_ADDRESS, () => new Promise(() => {}));
      open();
      await screen.findByLabelText(FIELD);

      submit("bc1qrefund");

      await waitFor(() => expect(screen.getByRole("button", { name: BUTTON })).toBeDisabled());
    });

    it("gives the field no name, so nothing is submitted without the script", async () => {
      openedAt(`#secret=${SECRET}`);
      pending();
      open();

      expect(await screen.findByLabelText(FIELD)).not.toHaveAttribute("name");
    });

    it("renders no form on the server, where no secret is held", () => {
      keep(EXCHANGE_ID, SECRET);

      const markup = renderToStaticMarkup(<ExchangeStatus exchangeId={EXCHANGE_ID} />);

      expect(markup).not.toContain("<form");
      expect(markup).not.toContain(SECRET);
    });
  });

  describe("Later deposits", () => {
    const FIELD = "Your Refund Address (BTC on Bitcoin)";
    const laterDeposit = (state: string, overrides: Record<string, unknown> = {}) => ({
      amount: { value: "0.3", asset: "BTC" },
      receivedAt: "2026-12-10T10:16:30Z",
      state,
      ...overrides,
    });
    const expiredWith = (...laterDeposits: unknown[]) =>
      answers({
        status: 200,
        body: exchangeBody({ status: "REFUND_PENDING", ownStatus: "EXPIRED", laterDeposits }),
      });

    it("shows Refund Pending with the Exchange's own details and asks for a Refund Address", async () => {
      openedAt(`#secret=${SECRET}`);
      expiredWith(laterDeposit("NO_REFUND_ADDRESS"));

      open();

      expect(await screen.findByLabelText(FIELD)).toBeVisible();
      expect(detail("Status")).toBe("Refund Pending");
      expect(screen.getByText(EXPIRED_NOTICE, { exact: false })).toBeVisible();
      expect(screen.getByText("0.3 BTC: Waiting for your Refund Address.")).toBeVisible();
    });

    it("asks for the private link before showing the form", async () => {
      expiredWith(laterDeposit("NO_REFUND_ADDRESS"));

      open();

      expect(await screen.findByText("Later deposits to this address")).toBeVisible();
      expect(screen.queryByLabelText(FIELD)).not.toBeInTheDocument();
      expect(screen.getByText("To give a Refund Address, open the private link", { exact: false })).toBeVisible();
    });

    it.each([
      ["CHECKING", "0.3 BTC: Being checked before it can be refunded."],
      ["ADDRESS_HELD", "0.3 BTC: Your Refund Address was received and is being checked before the refund is sent."],
      ["REFUNDING", "0.3 BTC: Being refunded to your Refund Address."],
      ["NOTHING_TO_REFUND", "0.3 BTC: Too small to refund after network fees."],
    ])("says a later deposit in %s with no form", async (state, line) => {
      openedAt(`#secret=${SECRET}`);
      expiredWith(laterDeposit(state));

      open();

      expect(await screen.findByText(line)).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("says a later deposit's refund waiting for an operator is taking longer than usual", async () => {
      expiredWith(laterDeposit("REFUNDING", { delayed: true }));

      open();

      const line = await screen.findByText("0.3 BTC: Being refunded to your Refund Address.", { exact: false });
      expect(line.closest("li")).toHaveTextContent(
        "0.3 BTC: Being refunded to your Refund Address. The refund is taking longer than usual. Our team has been told and is looking into it.",
      );
      expect(line.closest("li")?.textContent).not.toMatch(/screen|refus|held|hold|fee/i);
    });

    it("says nothing of a delay for a later deposit that is not delayed", async () => {
      expiredWith(laterDeposit("REFUNDING"));

      open();

      expect(await screen.findByText("0.3 BTC: Being refunded to your Refund Address.")).toBeVisible();
      expect(screen.queryByText("taking longer than usual", { exact: false })).not.toBeInTheDocument();
    });

    it("says what a refunded later deposit sent", async () => {
      expiredWith(
        laterDeposit("REFUNDED", { refundedAmount: { value: "0.2998", asset: "BTC" }, transactionHash: "0xrefund" }),
      );

      open();

      const hash = await screen.findByText("0xrefund");
      expect(hash.closest("li")).toHaveTextContent(
        "0.3 BTC: Refunded. 0.2998 BTC sent; network fees were deducted. Transaction: 0xrefund",
      );
    });

    it("shows no later deposits section without any", async () => {
      answers({ status: 200, body: exchangeBody({ status: "EXPIRED" }) });

      open();

      expect(await screen.findByText(EXPIRED_NOTICE, { exact: false })).toBeVisible();
      expect(screen.queryByText("Later deposits to this address")).not.toBeInTheDocument();
    });
  });

  describe("Awaiting Approval", () => {
    const MOVED = "The rate moved against you since you saw the Estimate, so this Exchange waits for your answer.";
    const NO_ANSWER = "Approve to go on at the new Estimate, or decline to have your deposit refunded.";
    const DEADLINE = "If no answer arrives by then, your deposit is refunded.";
    const APPROVED = "You approved the new Estimate, and the Exchange continues.";
    const DECLINED = "You declined the new Estimate, so your deposit will be refunded.";
    const NEEDS_LINK =
      "To answer, open the private link you saved when you created this Exchange, or the link in our email.";
    const TRY_AGAIN = "Your answer could not be sent just now. Try again.";
    const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

    const awaiting = (answer?: "APPROVED" | "DECLINED") => answers({ status: 200, body: awaitingApprovalBody(answer) });
    const button = (name: "Approve" | "Decline") => screen.getByRole("button", { name });
    const section = () => screen.getByRole("region", { name: "A new Estimate needs your answer" });
    const keys = () => service.callsTo(APPROVAL).map((call) => call.headers.get("Idempotency-Key"));
    async function openWithSecret() {
      openedAt(`#secret=${SECRET}`);
      open();
      await screen.findByRole("button", { name: "Approve" });
    }

    it("shows the original Estimate beside the new one and the deadline for the answer", async () => {
      awaiting();

      open();

      await screen.findByText(MOVED);
      expect(detail("Status")).toBe("Awaiting Approval");
      expect(detail("Original Estimate")).toBe("1 BTC for 60000 USDT");
      expect(detail("New Estimate")).toBe("1 BTC for 58700 USDT");
      expect(detail("Answer by")).toBe("5 December 2026, 10:30 UTC");
      expect(screen.getByText("5 December 2026, 10:30 UTC")).toHaveAttribute("dateTime", "2026-12-05T10:30:00Z");
      expect(screen.getByText(DEADLINE)).toBeVisible();
    });

    it("states no percentage and no number of hours", async () => {
      openedAt(`#secret=${SECRET}`);
      awaiting();

      open();

      await screen.findByText(MOVED);
      expect(section().textContent).not.toMatch(/%|percent|\d+\s*(h|hrs?|hours?)\b/i);
    });

    it("shows no Estimates side by side and no button while Exchanging", async () => {
      openedAt(`#secret=${SECRET}`);
      answers(exchange({ status: "EXCHANGING" }));

      open();

      await screen.findByText("Exchanging");
      expect(screen.queryByText("New Estimate")).not.toBeInTheDocument();
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it("shows an approve and a decline button with the action secret while no answer is given", async () => {
      openedAt(`#secret=${SECRET}`);
      awaiting();

      open();

      expect(await screen.findByRole("button", { name: "Approve" })).toBeEnabled();
      expect(button("Decline")).toBeEnabled();
      expect(screen.getByText(NO_ANSWER)).toBeVisible();
    });

    it("shows both Estimates and no button without the action secret and says the saved link or our email is needed", async () => {
      awaiting();

      open();

      expect(await screen.findByText(NEEDS_LINK)).toBeVisible();
      expect(detail("Original Estimate")).toBe("1 BTC for 60000 USDT");
      expect(detail("New Estimate")).toBe("1 BTC for 58700 USDT");
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it.each([
      ["APPROVED", APPROVED],
      ["DECLINED", DECLINED],
    ] as const)("says which answer was given and shows no button once it is %s", async (answer, text) => {
      openedAt(`#secret=${SECRET}`);
      awaiting(answer);

      open();

      expect(await screen.findByText(text)).toBeVisible();
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
      expect(screen.queryByText(NO_ANSWER)).not.toBeInTheDocument();
    });

    it.each([
      ["Approve", "APPROVE", "APPROVED", APPROVED],
      ["Decline", "DECLINE", "DECLINED", DECLINED],
    ] as const)(
      "sends %s with the action secret and a random Idempotency-Key and shows the Exchange answered",
      async (name, answer, onFile, text) => {
        awaiting();
        service.on(APPROVAL, () => ({ status: 200, body: awaitingApprovalBody(onFile) }));
        await openWithSecret();

        fireEvent.click(button(name));

        expect(await screen.findByText(text)).toBeVisible();
        expect(service.callsTo(APPROVAL).map((call) => [call.method, call.body])).toEqual([
          ["POST", { answer, actionSecret: SECRET }],
        ]);
        expect(keys()[0]).toMatch(UUID_V4);
        expect(screen.queryByRole("button")).not.toBeInTheDocument();
      },
    );

    it("sends the same Idempotency-Key again for the same answer and a new one for the other", async () => {
      awaiting();
      service.on(APPROVAL, () => apiError(503, "CSW-EXC-0020", "Service Unavailable"));
      await openWithSecret();

      fireEvent.click(button("Approve"));
      await waitFor(() => expect(service.callsTo(APPROVAL)).toHaveLength(1));
      await waitFor(() => expect(button("Approve")).toBeEnabled());
      fireEvent.click(button("Approve"));
      await waitFor(() => expect(service.callsTo(APPROVAL)).toHaveLength(2));
      await waitFor(() => expect(button("Decline")).toBeEnabled());
      fireEvent.click(button("Decline"));
      await waitFor(() => expect(service.callsTo(APPROVAL)).toHaveLength(3));

      const [first, retry, other] = keys();
      expect(first).toMatch(UUID_V4);
      expect(retry).toBe(first);
      expect(other).toMatch(UUID_V4);
      expect(other).not.toBe(first);
    });

    it("disables both buttons while the answer is on its way", async () => {
      awaiting();
      service.on(APPROVAL, () => new Promise(() => {}));
      await openWithSecret();

      fireEvent.click(button("Decline"));

      await waitFor(() => expect(button("Approve")).toBeDisabled());
      expect(button("Decline")).toBeDisabled();
    });

    it("keeps showing the answer when a read asked before it answers after it", async () => {
      openedAt(`#secret=${SECRET}`);
      let answerTheSecondRead: (answer: FakeAnswer) => void = () => {};
      let reads = 0;
      service.on(EXCHANGES, () => {
        reads += 1;
        if (reads === 1) {
          return { status: 200, body: awaitingApprovalBody() };
        }
        // The second read answers when the test says; later ones never do, so only the second can change the page.
        return new Promise<FakeAnswer>((resolve) => {
          if (reads === 2) {
            answerTheSecondRead = resolve;
          }
        });
      });
      open(EXCHANGE_ID, 0);
      await screen.findByRole("button", { name: "Approve" });
      await waitFor(() => expect(reads).toBe(2));
      fireEvent.click(button("Approve"));
      await screen.findByText(APPROVED);

      await act(async () => {
        answerTheSecondRead({ status: 200, body: awaitingApprovalBody() });
        await settle();
      });

      expect(screen.getByText(APPROVED)).toBeVisible();
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it("says this link cannot act on the Exchange when exchange-service refuses the secret", async () => {
      awaiting();
      service.on(APPROVAL, () => apiError(403, "CSW-EXC-0030", "The action secret does not allow acting"));
      await openWithSecret();

      fireEvent.click(button("Approve"));

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "This link cannot act on this Exchange. Open the private link you saved when you created it, or the link " +
          "in our email.",
      );
    });

    it("reads the Exchange again and shows it when it waits for no answer any more", async () => {
      answers(
        { status: 200, body: awaitingApprovalBody() },
        { status: 200, body: refundPendingBody("REFUNDING", { failedReason: "APPROVAL_TIMED_OUT" }) },
      );
      service.on(APPROVAL, () => apiError(409, "CSW-EXC-0032", "This Exchange waits for no answer"));
      await openWithSecret();

      fireEvent.click(button("Approve"));

      expect(
        await screen.findByText("No answer to the new Estimate came in time, so this Exchange cannot be completed."),
      ).toBeVisible();
      expect(detail("Status")).toBe("Refund Pending");
      expect(service.exchangeReads()).toHaveLength(2);
    });

    it.each([
      ["exchange-service is unavailable", apiError(503, "CSW-EXC-0020", "Service Unavailable")],
      ["exchange-service refuses the request", apiError(422, "CSW-EXC-0018", "The key was used with another answer")],
      ["no answer arrives", "no answer" as const],
    ])("asks to try again and lets the Guest press again when %s", async (_case, answer) => {
      awaiting();
      service.on(APPROVAL, () => answer);
      await openWithSecret();

      fireEvent.click(button("Approve"));

      expect(await screen.findByRole("alert")).toHaveTextContent(TRY_AGAIN);
      expect(button("Approve")).toBeEnabled();
      expect(button("Decline")).toBeEnabled();
    });
  });

  describe("Verifying", () => {
    const SCREENING_REASON = "Your deposit is held for a compliance review before anything moves.";
    const REVIEW_REASON = "Your Exchange is held for a review before anything moves.";
    const CONTACT = `quoting your Exchange ID ${EXCHANGE_ID}`;

    it("says the deposit is held for a compliance review and links an email to support with the Exchange ID", async () => {
      answers(exchange({ status: "VERIFYING", verifyingReason: "DEPOSIT_SCREENING", deposit: depositBody() }));

      open();

      await screen.findByText("Verifying");
      expect(screen.getByText(SCREENING_REASON, { exact: false })).toBeInTheDocument();
      expect(screen.getByText(CONTACT, { exact: false })).toBeInTheDocument();
      const link = screen.getByRole("link", { name: SUPPORT_EMAIL });
      expect(link.getAttribute("href")).toBe(
        supportMailto(SUPPORT_EMAIL, { message: "My Exchange is held for a review.", exchangeId: EXCHANGE_ID }),
      );
    });

    it.each([{ verifyingReason: "KYC" }, {}])(
      "says the Exchange is held for a review for a reason it does not know (%o)",
      async (reason) => {
        answers(exchange({ status: "VERIFYING", ...reason }));

        open();

        await screen.findByText("Verifying");
        expect(screen.getByText(REVIEW_REASON, { exact: false })).toBeInTheDocument();
        expect(screen.getByRole("link", { name: SUPPORT_EMAIL })).toBeInTheDocument();
      },
    );

    it("names no screening vendor, result or figure", async () => {
      answers(exchange({ status: "VERIFYING", verifyingReason: "DEPOSIT_SCREENING" }));

      const { container } = open();

      await screen.findByText("Verifying");
      expect(container.textContent).not.toMatch(/didit|flagged|score|risk|\d+ (minutes|hours)/i);
    });

    const IRREGULAR_REASON = "We received another deposit to this address that this Exchange did not take.";
    const overlaid = (body: Record<string, unknown>) => ({
      ...body,
      status: "VERIFYING",
      verifyingReason: "IRREGULAR_DEPOSIT",
      ownStatus: body.status,
    });

    it("says another deposit is under review for an irregular deposit", async () => {
      answers(exchange(overlaid({ status: "CONFIRMING", deposit: depositBody() })));

      open();

      await screen.findByText("Verifying");
      expect(
        screen.getByText(
          "We received another deposit to this address that this Exchange did not take. Our team is handling it.",
        ),
      ).toBeInTheDocument();
      expect(screen.getByRole("heading", { name: "Another deposit to this address" })).toBeVisible();
      expect(screen.queryByText(/return it|held for/i)).not.toBeInTheDocument();
      expect(screen.getByRole("link", { name: SUPPORT_EMAIL })).toHaveAttribute(
        "href",
        supportMailto(SUPPORT_EMAIL, {
          message: "I have a question about another deposit to my Exchange's address.",
          exchangeId: EXCHANGE_ID,
        }),
      );
    });

    it("says only that a later deposit is under review", async () => {
      answers(
        exchange({
          status: "VERIFYING",
          verifyingReason: "DEPOSIT_REVIEW",
          ownStatus: "FINISHED",
          deposit: depositBody(),
        }),
      );

      open();

      await screen.findByText("Verifying");
      const notice = screen.getByRole("region", { name: "A later deposit to this address" });
      expect(notice).toHaveTextContent("A later deposit to this address is under review. Our team is handling it.");
      expect(notice.textContent).not.toMatch(/compliance|screen|refund|return|held/i);
      expect(screen.getByRole("link", { name: SUPPORT_EMAIL })).toHaveAttribute(
        "href",
        supportMailto(SUPPORT_EMAIL, {
          message: "I have a question about a later deposit to my Exchange's address.",
          exchangeId: EXCHANGE_ID,
        }),
      );
    });

    it("still says the funds are safe of a delayed Sending Exchange under the overlay", async () => {
      answers(exchange(overlaid({ status: "SENDING", deposit: depositBody(), delayed: true })));

      open();

      await screen.findByText("Verifying");
      expect(screen.getByText(/Your funds are safe\./)).toBeInTheDocument();
    });

    it("still asks for the answer of an Exchange Awaiting Approval under the overlay", async () => {
      answers({ status: 200, body: overlaid(awaitingApprovalBody()) });
      openedAt(`#secret=${SECRET}`);

      open();

      expect(await screen.findByRole("button", { name: "Approve" })).toBeVisible();
      expect(screen.getByText("Verifying")).toBeInTheDocument();
      expect(screen.getByText(IRREGULAR_REASON, { exact: false })).toBeInTheDocument();
    });

    it("still asks for a Refund Address of an Exchange in Refund Pending under the overlay", async () => {
      answers({ status: 200, body: overlaid(refundPendingBody("NO_REFUND_ADDRESS")) });

      open();

      expect(await screen.findByText("Claim your refund")).toBeVisible();
      expect(screen.getByText("Verifying")).toBeInTheDocument();
    });

    it("still shows the deposit instructions of a Waiting Exchange under the overlay", async () => {
      answers(exchange(overlaid({ status: "WAITING" })));

      open();

      expect(await screen.findByText("Send your deposit")).toBeVisible();
      expect(screen.getByText("Verifying")).toBeInTheDocument();
    });

    it("shows no review notice and no support link outside Verifying", async () => {
      answers(exchange({ status: "CONFIRMING", deposit: depositBody() }));

      open();

      await screen.findByText("Confirming");
      expect(screen.queryByText(SCREENING_REASON, { exact: false })).not.toBeInTheDocument();
      expect(screen.queryByText(REVIEW_REASON, { exact: false })).not.toBeInTheDocument();
      expect(screen.queryByRole("link", { name: SUPPORT_EMAIL })).not.toBeInTheDocument();
    });
  });

  describe("taking longer than usual", () => {
    const DELAYED_NOTICE = "This Exchange is taking longer than usual. Our team has been told and is looking into it.";

    it("says the Exchange is taking longer than usual beside its Status", async () => {
      answers(exchange({ status: "CONFIRMING", deposit: depositBody({ confirmations: 2 }), delayed: true }));

      open();

      await screen.findByText("Confirming");
      expect(screen.getByText(DELAYED_NOTICE)).toBeInTheDocument();
    });

    it.each(["EXCHANGING", "SENDING"])("also says the funds are safe in %s", async (status) => {
      answers(
        exchange({ status, deposit: depositBody({ confirmations: 2, requiredConfirmations: 2 }), delayed: true }),
      );

      open();

      expect(await screen.findByText(`${DELAYED_NOTICE} Your funds are safe.`)).toBeInTheDocument();
    });

    it("does not mention the funds while confirming", async () => {
      answers(exchange({ status: "CONFIRMING", deposit: depositBody({ confirmations: 2 }), delayed: true }));

      open();

      await screen.findByText("Confirming");
      expect(screen.queryByText("Your funds are safe.", { exact: false })).not.toBeInTheDocument();
    });

    it("says nothing of it when the Exchange is not delayed", async () => {
      answers(exchange({ status: "CONFIRMING", deposit: depositBody({ confirmations: 2 }), delayed: false }));

      open();

      await screen.findByText("Confirming");
      expect(screen.queryByText(DELAYED_NOTICE)).not.toBeInTheDocument();
    });
  });

  describe("other Statuses", () => {
    it.each(["CONFIRMING", "EXPIRED", "FINISHED", "ON_HOLD"])("shows no deposit instructions in %s", async (status) => {
      answers(exchange({ status }));

      open();

      await screen.findByText("You send");
      expect(screen.queryByText("bc1q-deposit")).not.toBeInTheDocument();
      expect(screen.queryByText("Send by")).not.toBeInTheDocument();
      expect(screen.queryByText(DETECTION_NOTICE, { exact: false })).not.toBeInTheDocument();
    });
  });

  describe("Expired", () => {
    it("says no deposit arrived and links to a new Exchange on the same pair", async () => {
      answers(exchange({ status: "EXPIRED" }));

      open();

      await screen.findByText("Expired");
      expect(screen.getByText(EXPIRED_NOTICE)).toBeInTheDocument();
      expect(screen.getByRole("link", { name: NEW_EXCHANGE })).toHaveAttribute("href", "/?send=btc&receive=eth");
      expect(screen.queryByText("bc1q-deposit")).not.toBeInTheDocument();
    });

    it("offers no new Exchange while the Exchange is Waiting", async () => {
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.queryByRole("link", { name: NEW_EXCHANGE })).not.toBeInTheDocument();
      expect(screen.queryByText(EXPIRED_NOTICE)).not.toBeInTheDocument();
    });

    it("keeps asking, and shows Confirming once a late deposit arrives", async () => {
      answers(exchange({ status: "EXPIRED" }), exchange({ status: "CONFIRMING" }));

      open(EXCHANGE_ID, 0);

      await screen.findByText("Expired");
      expect(await screen.findByText("Confirming")).toBeInTheDocument();
      expect(screen.queryByRole("link", { name: NEW_EXCHANGE })).not.toBeInTheDocument();
    });
  });

  describe("read-only", () => {
    it("offers no action and says the saved link or our email is needed to act", async () => {
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.getByText(READ_ONLY_NOTICE, { exact: false })).toBeInTheDocument();
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
      expect(screen.queryByRole("form")).not.toBeInTheDocument();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it.each([
      ["an empty secret", "#secret="],
      ["a malformed secret", "#secret=abc"],
      ["another fragment", "#top"],
    ])("stays read-only when the link carries %s", async (_case, fragment) => {
      openedAt(fragment);
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.getByText(READ_ONLY_NOTICE, { exact: false })).toBeInTheDocument();
      expect(screen.queryByText(CAN_ACT_NOTICE, { exact: false })).not.toBeInTheDocument();
    });

    it("stays read-only when this browser kept a malformed secret", async () => {
      keep(EXCHANGE_ID, "abc");
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.getByText(READ_ONLY_NOTICE, { exact: false })).toBeInTheDocument();
    });

    it("stays read-only when the browser refuses to read its storage", async () => {
      vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
        throw new DOMException("The operation is insecure.", "SecurityError");
      });
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.getByText(READ_ONLY_NOTICE, { exact: false })).toBeInTheDocument();
    });

    it("stays read-only for another Exchange than the one this browser kept", async () => {
      keep("7c9e6679-7425-40de-944b-e07fc1f90ae7", SECRET);
      answers(exchange());

      open();

      await screen.findByText("Waiting");
      expect(screen.getByText(READ_ONLY_NOTICE, { exact: false })).toBeInTheDocument();
    });
  });

  describe("able to act", () => {
    it("holds the secret of a private link opened in a browser that did not create the Exchange", async () => {
      openedAt(`#secret=${SECRET}`);
      answers(exchange());

      open();

      await screen.findByText(CAN_ACT_NOTICE, { exact: false });
      expect(screen.getByText("Waiting")).toBeInTheDocument();
      expect(screen.queryByText(READ_ONLY_NOTICE, { exact: false })).not.toBeInTheDocument();
      // No action exists yet in this Status: the page promises none it cannot offer.
      expect(screen.queryByRole("button")).not.toBeInTheDocument();
      expect(screen.queryByRole("form")).not.toBeInTheDocument();
    });

    it("keeps nothing in the storage of a browser that did not create the Exchange", async () => {
      openedAt(`#secret=${SECRET}`);
      answers(exchange());

      open();

      await screen.findByText(CAN_ACT_NOTICE, { exact: false });
      expect(window.localStorage.length).toBe(0);
    });

    it("holds the secret this browser kept for the Exchange when opened by its Exchange ID", async () => {
      keep(EXCHANGE_ID, SECRET);
      answers(exchange());

      open();

      await screen.findByText(CAN_ACT_NOTICE, { exact: false });
      expect(screen.queryByText(READ_ONLY_NOTICE, { exact: false })).not.toBeInTheDocument();
    });

    it("holds the secret of a link opened while the page is open", async () => {
      answers(exchange());
      open();
      await screen.findByText(READ_ONLY_NOTICE, { exact: false });

      window.location.hash = `#secret=${SECRET}`;

      expect(await screen.findByText(CAN_ACT_NOTICE, { exact: false })).toBeInTheDocument();
      expect(screen.queryByText(READ_ONLY_NOTICE, { exact: false })).not.toBeInTheDocument();
    });

    it("sends the secret in no request", async () => {
      openedAt(`#secret=${SECRET}`);
      keep(EXCHANGE_ID, OTHER_SECRET);
      answers(exchange());

      open();

      await screen.findByText(CAN_ACT_NOTICE, { exact: false });
      const sent = service.calls().map((call) => JSON.stringify([call.url.href, [...call.headers], call.body]));
      expect(sent.filter((request) => request.includes(SECRET) || request.includes(OTHER_SECRET))).toEqual([]);
    });
  });

  describe("not found", () => {
    it("says no Exchange was found for an Exchange ID exchange-service does not know", async () => {
      answers(apiError(404, "CSW-EXC-0019", "No Exchange has this Exchange ID"));

      open();

      expect(await screen.findByRole("alert")).toHaveTextContent(NOT_FOUND);
      expect(screen.getByRole("alert")).toHaveTextContent("Check it against the private link you saved or our email.");
      expect(screen.queryByText("Status")).not.toBeInTheDocument();
      expect(screen.queryByText(READ_ONLY_NOTICE, { exact: false })).not.toBeInTheDocument();
    });

    it.each(["abc", "0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5", "../assets", `${EXCHANGE_ID}x`])(
      "says no Exchange was found for %s without asking exchange-service",
      (exchangeId) => {
        open(exchangeId);

        expect(screen.getByRole("alert")).toHaveTextContent(NOT_FOUND);
        expect(service.fetch).not.toHaveBeenCalled();
      },
    );

    it("keeps trying on a 404 that is not exchange-service's answer", async () => {
      answers({ status: 404, body: "<html>Not Found</html>" });

      open();

      expect(
        await screen.findByText("This Exchange cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
      expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    });

    it("keeps trying on a 404 whose code does not say the Exchange is unknown", async () => {
      answers(apiError(404, "CSW-EXC-0003", "No route for this path"));

      open();

      expect(
        await screen.findByText("This Exchange cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
      expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    });

    it("asks for an Exchange ID written in capitals", async () => {
      answers(exchange());

      open(EXCHANGE_ID.toUpperCase());

      await screen.findByText("Waiting");
      expect(service.exchangeReads()).toHaveLength(1);
    });
  });

  describe("polling", () => {
    it("shows a new Status without a reload", async () => {
      answers(exchange(), exchange({ status: "CONFIRMING" }));

      open(EXCHANGE_ID, 0);

      await screen.findByText("Waiting");
      expect(await screen.findByText("Confirming")).toBeInTheDocument();
    });

    it.each(["FINISHED", "REFUNDED"])("asks no more once the Status is %s", async (status) => {
      answers(exchange({ status }));

      open(EXCHANGE_ID, 0);

      await screen.findByText("You send");
      await settle();
      expect(service.exchangeReads()).toHaveLength(1);
    });

    it("keeps asking while the Exchange is Failed", async () => {
      answers(exchange({ status: "FAILED" }));

      open(EXCHANGE_ID, 0);

      await waitFor(() => expect(service.exchangeReads().length).toBeGreaterThan(2));
    });

    it("asks no more once the Exchange is not found", async () => {
      answers(apiError(404, "CSW-EXC-0019", "No Exchange has this Exchange ID"));

      open(EXCHANGE_ID, 0);

      await screen.findByRole("alert");
      await settle();
      expect(service.exchangeReads()).toHaveLength(1);
    });

    it("keeps the last Exchange and says the refresh failed when a later read fails", async () => {
      answers(exchange(), apiError(503, "CSW-EXC-0020", "Service Unavailable"));

      open(EXCHANGE_ID, 0);

      expect(await screen.findByText(STALE)).toBeInTheDocument();
      expect(detail("Status")).toBe("Waiting");
      expect(detail("Deposit Address")).toBe("bc1q-deposit");
      await waitFor(() => expect(service.exchangeReads().length).toBeGreaterThan(2));
    });

    it("stops saying the refresh failed once a read succeeds again", async () => {
      answers(exchange(), "no answer", exchange({ status: "CONFIRMING" }));

      open(EXCHANGE_ID, 0);

      await screen.findByText("Confirming");
      expect(screen.queryByText(STALE)).not.toBeInTheDocument();
    });

    it("says the Exchange cannot be shown yet and asks again when the first read fails", async () => {
      answers(apiError(503, "CSW-EXC-0020", "Service Unavailable"), exchange());

      open(EXCHANGE_ID, 0);

      expect(await screen.findByText("Waiting")).toBeInTheDocument();
      expect(service.exchangeReads().length).toBeGreaterThanOrEqual(2);
    });

    it("says the Exchange cannot be shown right now while no read has succeeded", async () => {
      answers("no answer");

      open();

      expect(
        await screen.findByText("This Exchange cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
    });

    it("asks for the Assets again until they are known, then no more", async () => {
      let assetReads = 0;
      service.on("/v1/guest/assets", () =>
        assetReads++ === 0
          ? apiError(503, "CSW-EXC-0012", "Service Unavailable")
          : { status: 200, body: [{ asset: "BTC", network: "BITCOIN", decimals: 8 }] },
      );
      answers(exchange());

      open(EXCHANGE_ID, 0);

      await screen.findByText("bc1q-deposit");
      await waitFor(() => expect(service.exchangeReads().length).toBeGreaterThan(4));
      expect(service.requestsTo("/v1/guest/assets")).toHaveLength(2);
    });

    it("shows the Status while the Assets have not answered", async () => {
      service.on("/v1/guest/assets", () => new Promise<FakeAnswer>(() => {}));
      answers(exchange());

      open();

      expect(
        await screen.findByText("The deposit instructions cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
      expect(detail("Status")).toBe("Waiting");
    });

    it("keeps asking for the Exchange while the Assets have not answered, with one Assets read on its way", async () => {
      service.on("/v1/guest/assets", () => new Promise<FakeAnswer>(() => {}));
      answers(exchange(), exchange({ status: "CONFIRMING" }));

      open(EXCHANGE_ID, 0);

      expect(await screen.findByText("Confirming")).toBeInTheDocument();
      expect(service.requestsTo("/v1/guest/assets")).toHaveLength(1);
    });

    it("never shows one Exchange under another Exchange ID", async () => {
      const other = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
      service.on(EXCHANGES, (_query, url) =>
        url.pathname.endsWith(EXCHANGE_ID) ? exchange() : apiError(503, "CSW-EXC-0020", "Service Unavailable"),
      );
      const page = open();
      await screen.findByText("bc1q-deposit");

      page.rerender(<ExchangeStatus exchangeId={other} pollMs={NO_SECOND_READ} />);

      expect(
        await screen.findByText("This Exchange cannot be shown right now. This page keeps trying."),
      ).toBeInTheDocument();
      expect(screen.queryByText("bc1q-deposit")).not.toBeInTheDocument();
      expect(screen.queryByText(EXCHANGE_ID)).not.toBeInTheDocument();
    });

    it("makes no read after the Guest leaves the page", async () => {
      answers(exchange());
      const page = open(EXCHANGE_ID, 0);
      await screen.findByText("Waiting");

      page.unmount();

      const reads = service.exchangeReads().length;
      await settle();
      expect(service.exchangeReads()).toHaveLength(reads);
    });
  });
});

// Long enough for several reads at a 0 ms interval.
function settle() {
  return new Promise((resolve) => setTimeout(resolve, 50));
}
