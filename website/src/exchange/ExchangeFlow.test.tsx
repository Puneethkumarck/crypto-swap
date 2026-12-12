import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";

import {
  apiError,
  EXCHANGE_ID,
  estimateBody,
  exchangeBody,
  fakeExchangeService,
  type FakeAnswer,
} from "@/test/fake-exchange-service";

import { ADDRESS_CAUSES } from "./ExchangeForm";
import type { Scan } from "./QrScanner";
import {
  COULD_NOT_CREATE,
  CREATION_PAUSED,
  NO_DEPOSIT_ADDRESS,
  TOO_MANY_ATTEMPTS,
  TOO_MANY_WAITING,
  ExchangeFlow,
  NOT_ACCEPTED,
  NOT_CONFIRMED,
  NOT_KEPT,
  REFUND_SCREENING_REFUSED,
  SAVE_THE_LINK,
  SCREENING_REFUSED,
  UNAVAILABLE,
} from "./ExchangeFlow";
import { STORAGE_KEY } from "./exchange-store";

const VERSION_4_UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const SECRET = /^[A-Za-z0-9_-]{43}$/;
const CREATE = "/v1/guest/exchanges";
const INVALID_RECIPIENT =
  "The Recipient Address is not a valid ETH address: it does not have the format of an address on the Ethereum network";

describe("ExchangeFlow", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    service.on("/v1/guest/estimates", () => ({
      status: 200,
      body: estimateBody("BTC", "ETH", "SEND", "0.5", "9.93905"),
    }));
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    window.localStorage.clear();
  });

  const field = (name: string) => screen.getByRole<HTMLInputElement>("textbox", { name });
  const type = (input: HTMLInputElement, text: string) => fireEvent.change(input, { target: { value: text } });
  const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
  const review = () => screen.getByRole("region", { name: "Review your Exchange" });
  const detail = (within_: HTMLElement, term: string) =>
    within(within_).getByText(term, { selector: "dt" }).nextElementSibling as HTMLElement;
  const creations = () => service.callsTo(CREATE);
  const sentBody = (index = 0) => creations()[index]?.body as Record<string, unknown>;
  const describedText = (input: HTMLInputElement) =>
    (input.getAttribute("aria-describedby") ?? "")
      .split(" ")
      .map((id) => document.getElementById(id)?.textContent ?? "")
      .join(" ");

  async function fillAndReview(
    details: { recipient?: string; refund?: string; email?: string; scanFirst?: boolean } = {},
    scan?: Scan,
  ) {
    render(<ExchangeFlow debounceMs={0} scan={scan} />);
    await screen.findByRole("form", { name: "Exchange" });
    type(field("Amount to send"), "0.5");
    await waitFor(() => expect(field("Amount to get").value).toBe("9.93905"));
    if (details.scanFirst) {
      press("Scan QR code");
    }
    type(field("Recipient Address"), details.recipient ?? "0xRecipient");
    if (details.refund) {
      type(field("Refund Address (optional)"), details.refund);
    }
    if (details.email) {
      type(field("Email (optional)"), details.email);
    }
    press("Review");
  }

  async function createExchange() {
    await fillAndReview();
    press("Create Exchange");
    await screen.findByRole("region", { name: "Your Exchange is created" });
  }

  describe("review", () => {
    it("shows the pair, the amounts, the addresses and the legal links before anything is created", async () => {
      await fillAndReview();

      const screen_ = review();
      expect(detail(screen_, "You send")).toHaveTextContent("0.5 BTC (BTC on Bitcoin)");
      expect(detail(screen_, "You get about")).toHaveTextContent("9.93905 ETH (ETH on Ethereum)");
      expect(detail(screen_, "Recipient Address")).toHaveTextContent("0xRecipient");
      expect(detail(screen_, "Refund Address")).toHaveTextContent("None given.");
      expect(detail(screen_, "Email")).toHaveTextContent("None given.");
      expect(within(screen_).getByText(/The Estimate is not a guarantee/)).toBeInTheDocument();
      expect(within(screen_).getByRole("link", { name: "Terms of Service" })).toHaveAttribute("href", "/terms");
      expect(within(screen_).getByRole("link", { name: "Privacy Policy" })).toHaveAttribute("href", "/privacy");
      expect(within(screen_).getByRole("link", { name: "AML/KYC policy" })).toHaveAttribute("href", "/aml-kyc");
      // A new tab, so that reading a policy does not leave the review and lose the entries.
      within(screen_)
        .getAllByRole("link")
        .forEach((link) => {
          expect(link).toHaveAttribute("target", "_blank");
          expect(link).toHaveAttribute("rel", "noopener noreferrer");
        });
      expect(document.body.textContent).not.toContain("bc1q-deposit");
      expect(creations()).toHaveLength(0);
      expect(screen.queryByRole("form", { name: "Exchange" })).not.toBeInTheDocument();
    });

    it("shows the Refund Address and the email when given", async () => {
      await fillAndReview({ refund: "bc1qrefund", email: "guest@example.com" });

      expect(detail(review(), "Refund Address")).toHaveTextContent("bc1qrefund");
      expect(detail(review(), "Email")).toHaveTextContent("guest@example.com");
    });

    it("stops the camera when the review is shown while scanning", async () => {
      let stopped: AbortSignal | undefined;
      let read: (text: string) => void = () => {};
      const scan: Scan = (_video, signal) => {
        stopped = signal;
        return new Promise((resolve) => (read = resolve));
      };
      await fillAndReview({ scanFirst: true }, scan);

      expect(stopped?.aborted).toBe(true);
      read("0xScannedLater");
      press("Back");

      await screen.findByRole("form", { name: "Exchange" });
      expect(field("Recipient Address").value).toBe("0xRecipient");
    });

    it("goes back to the form with every entry kept", async () => {
      await fillAndReview({ refund: "bc1qrefund", email: "guest@example.com" });

      press("Back");

      expect(field("Amount to send").value).toBe("0.5");
      expect(field("Recipient Address").value).toBe("0xRecipient");
      expect(field("Refund Address (optional)").value).toBe("bc1qrefund");
      expect(field("Email (optional)").value).toBe("guest@example.com");
      expect(screen.queryByRole("region", { name: "Review your Exchange" })).not.toBeInTheDocument();
    });
  });

  describe("creation", () => {
    it("sends the entries with a browser-made idempotency key and action secret", async () => {
      await createExchange();

      expect(creations()).toHaveLength(1);
      expect(creations()[0]?.headers.get("Idempotency-Key")).toMatch(VERSION_4_UUID);
      const body = sentBody();
      expect(body.actionSecret).toMatch(SECRET);
      expect({ ...body, actionSecret: "made" }).toEqual({
        send: "BTC",
        receive: "ETH",
        side: "SEND",
        amount: "0.5",
        recipientAddress: "0xRecipient",
        actionSecret: "made",
      });
    });

    it("sends one request when Create is pressed twice", async () => {
      let answer: (value: FakeAnswer) => void = () => {};
      service.on(CREATE, () => new Promise<FakeAnswer>((resolve) => (answer = resolve)));
      await fillAndReview();

      const button = screen.getByRole("button", { name: "Create Exchange" });
      fireEvent.click(button);
      fireEvent.click(button);
      await waitFor(() => expect(creations()).toHaveLength(1));
      answer({ status: 201, body: exchangeBody() });

      await screen.findByRole("region", { name: "Your Exchange is created" });
      expect(creations()).toHaveLength(1);
    });

    it("retries a creation that got no answer with the same key and secret", async () => {
      let first = true;
      service.on(CREATE, () => {
        const answer: FakeAnswer = first ? "no answer" : { status: 201, body: exchangeBody() };
        first = false;
        return answer;
      });
      await fillAndReview();

      press("Create Exchange");
      expect(await screen.findByRole("alert")).toHaveTextContent(NOT_CONFIRMED);
      press("Try again");

      await screen.findByRole("region", { name: "Your Exchange is created" });
      const [one, two] = creations();
      expect(two?.headers.get("Idempotency-Key")).toBe(one?.headers.get("Idempotency-Key"));
      expect(sentBody(1).actionSecret).toBe(sentBody(0).actionSecret);
    });

    it("says the Exchange could not be created right now when exchange-service is unavailable, and retries the same", async () => {
      let first = true;
      service.on(CREATE, () => {
        const answer = first
          ? apiError(503, "CSW-EXC-0020", "Service Unavailable")
          : { status: 201, body: exchangeBody() };
        first = false;
        return answer;
      });
      await fillAndReview();

      press("Create Exchange");
      expect(await screen.findByRole("alert")).toHaveTextContent(UNAVAILABLE);
      press("Try again");

      await screen.findByRole("region", { name: "Your Exchange is created" });
      expect(creations()[1]?.headers.get("Idempotency-Key")).toBe(creations()[0]?.headers.get("Idempotency-Key"));
      expect(sentBody(1).actionSecret).toBe(sentBody(0).actionSecret);
    });

    it("says the Exchange could not be created and lets the Guest try again when the browser cannot make the secrets", async () => {
      await fillAndReview();
      vi.spyOn(crypto, "getRandomValues").mockImplementationOnce(() => {
        throw new Error("No randomness");
      });

      press("Create Exchange");

      expect(await screen.findByRole("alert")).toHaveTextContent(UNAVAILABLE);
      expect(creations()).toHaveLength(0);
      expect(screen.getByRole("button", { name: "Back" })).toBeEnabled();
      press("Try again");
      await screen.findByRole("region", { name: "Your Exchange is created" });
    });

    it("shows a replay answered 200 like a created Exchange", async () => {
      service.on(CREATE, () => ({ status: 200, body: exchangeBody() }));

      await createExchange();

      expect(screen.getByText(EXCHANGE_ID)).toBeInTheDocument();
    });

    it("makes a new key and secret once the entries change", async () => {
      service.on(CREATE, () => "no answer");
      await fillAndReview();
      press("Create Exchange");
      await screen.findByRole("alert");

      press("Back");
      type(field("Recipient Address"), "0xOther");
      press("Review");
      press("Create Exchange");

      await waitFor(() => expect(creations()).toHaveLength(2));
      expect(creations()[1]?.headers.get("Idempotency-Key")).not.toBe(creations()[0]?.headers.get("Idempotency-Key"));
      expect(sentBody(1).actionSecret).not.toBe(sentBody(0).actionSecret);
    });
  });

  describe("refusals", () => {
    async function refusedWith(answer: FakeAnswer) {
      service.on(CREATE, () => answer);
      await fillAndReview({ refund: "bc1qrefund", email: "guest@example.com" });
      press("Create Exchange");
      await screen.findByRole("form", { name: "Exchange" });
    }

    function expectEntriesKept() {
      expect(field("Amount to send").value).toBe("0.5");
      expect(field("Recipient Address").value).toBe("0xRecipient");
      expect(field("Refund Address (optional)").value).toBe("bc1qrefund");
      expect(field("Email (optional)").value).toBe("guest@example.com");
    }

    it("shows an invalid Recipient Address beside its field with the common causes", async () => {
      await refusedWith(apiError(400, "CSW-EXC-0015", INVALID_RECIPIENT));

      const text = describedText(field("Recipient Address"));
      expect(text).toContain(INVALID_RECIPIENT);
      ADDRESS_CAUSES.forEach((cause) => expect(text).toContain(cause));
      expectEntriesKept();
    });

    it("shows an invalid Refund Address beside its field with the common causes", async () => {
      const INVALID_REFUND = "The Refund Address is not a valid BTC address: it fails the Bitcoin network's check";
      await refusedWith(apiError(400, "CSW-EXC-0016", INVALID_REFUND));

      const text = describedText(field("Refund Address (optional)"));
      expect(text).toContain(INVALID_REFUND);
      expect(text).toContain(ADDRESS_CAUSES[0]);
      expectEntriesKept();
    });

    it("says a Recipient Address refused by screening cannot be used", async () => {
      await refusedWith(apiError(400, "CSW-EXC-0017", "The Recipient Address cannot be used"));

      expect(describedText(field("Recipient Address"))).toContain(SCREENING_REFUSED);
      expectEntriesKept();
    });

    it("says a Refund Address refused by screening cannot be used", async () => {
      await refusedWith(apiError(400, "CSW-EXC-0048", "The Refund Address cannot be used"));

      expect(describedText(field("Refund Address (optional)"))).toContain(REFUND_SCREENING_REFUSED);
      expectEntriesKept();
    });

    it("shows an amount refused at creation beside the amount", async () => {
      const ABOVE = "The amount to send is above the maximum of 100 BTC";
      await refusedWith(apiError(400, "CSW-EXC-0011", ABOVE));

      expect(describedText(field("Amount to send"))).toContain(ABOVE);
      expectEntriesKept();
    });

    it("shows a field exchange-service refused as malformed beside that field", async () => {
      await refusedWith(apiError(400, "CSW-EXC-0001", "The request is invalid", { email: ["must be an email"] }));

      expect(describedText(field("Email (optional)"))).toContain(NOT_ACCEPTED);
      expectEntriesKept();
    });

    it.each([
      ["CSW-EXC-0021", "Creation of new Exchanges is paused for BTC to ETH; try again later", CREATION_PAUSED],
      [
        "CSW-EXC-0027",
        "Too many Exchanges were started from your connection recently; try again later",
        TOO_MANY_ATTEMPTS,
      ],
      ["CSW-EXC-0028", "Too many Exchanges started from your connection are waiting for a deposit", TOO_MANY_WAITING],
      ["CSW-EXC-0029", "No Deposit Address for BTC is free right now; try again later", NO_DEPOSIT_ADDRESS],
    ])("shows its own message beside the Review button for %s", async (code, message, shown) => {
      await refusedWith(apiError(409, code, message));

      expect(screen.getByRole("alert")).toHaveTextContent(shown);
      expect(shown).not.toMatch(/[0-9]/);
      expectEntriesKept();
    });

    it("shows any other refusal beside the Review button", async () => {
      await refusedWith(apiError(422, "CSW-EXC-0018", "The Idempotency-Key was used for another request"));

      expect(screen.getByRole("alert")).toHaveTextContent(COULD_NOT_CREATE);
      expectEntriesKept();
    });

    it("sends a corrected request with a new key", async () => {
      let first = true;
      service.on(CREATE, () => {
        const answer = first ? apiError(400, "CSW-EXC-0015", INVALID_RECIPIENT) : { status: 201, body: exchangeBody() };
        first = false;
        return answer;
      });
      await fillAndReview();
      press("Create Exchange");
      await screen.findByRole("form", { name: "Exchange" });

      type(field("Recipient Address"), "0xFixed");
      press("Review");
      press("Create Exchange");

      await screen.findByRole("region", { name: "Your Exchange is created" });
      expect(creations()[1]?.headers.get("Idempotency-Key")).not.toBe(creations()[0]?.headers.get("Idempotency-Key"));
    });
  });

  describe("created", () => {
    it("shows the Exchange ID and the private link carrying the secret in its fragment", async () => {
      await createExchange();

      const created = screen.getByRole("region", { name: "Your Exchange is created" });
      expect(detail(created, "Exchange ID")).toHaveTextContent(EXCHANGE_ID);
      expect(detail(created, "Your private link")).toHaveTextContent(
        `${window.location.origin}/exchanges/${EXCHANGE_ID}#secret=${String(sentBody().actionSecret)}`,
      );
      expect(within(created).getByRole("button", { name: "Copy link" })).toBeInTheDocument();
      expect(within(created).getByRole("note")).toHaveTextContent(SAVE_THE_LINK);
    });

    it("shows the deposit instructions from the answer", async () => {
      service.on(CREATE, () => ({
        status: 201,
        body: exchangeBody({ sendAmount: { value: "0.50306599", asset: "BTC" } }),
      }));

      await createExchange();

      const deposit = screen.getByRole("region", { name: "Send your deposit" });
      expect(detail(deposit, "Amount to send")).toHaveTextContent("0.50306599 BTC");
      expect(detail(deposit, "Deposit Address")).toHaveTextContent("bc1q-deposit");
    });

    it("keeps the Exchange and its action secret in the browser's local storage", async () => {
      await createExchange();

      const stored = JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "{}") as Record<
        string,
        { actionSecret: string }
      >;
      expect(Object.keys(stored)).toEqual([EXCHANGE_ID]);
      expect(stored[EXCHANGE_ID]?.actionSecret).toBe(sentBody().actionSecret);
    });

    it("still shows the link when the browser cannot keep it", async () => {
      vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
        throw new DOMException("Blocked", "SecurityError");
      });

      await createExchange();

      expect(screen.getByText(NOT_KEPT)).toBeInTheDocument();
      expect(screen.getByText(new RegExp(`#secret=${String(sentBody().actionSecret)}`))).toBeInTheDocument();
      expect(screen.getByRole("region", { name: "Send your deposit" })).toBeInTheDocument();
    });

    it("sends the action secret in no request but the creation", async () => {
      await createExchange();

      const secret = String(sentBody().actionSecret);
      const carrying = service
        .calls()
        .filter((call) => call.url.href.includes(secret) || JSON.stringify(call.body ?? "").includes(secret));
      expect(carrying.map((call) => `${call.method} ${call.url.pathname}`)).toEqual([`POST ${CREATE}`]);
    });
  });
});
