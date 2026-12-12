import {
  apiError,
  APPROVAL,
  awaitingApprovalBody,
  depositBody,
  estimateBody,
  EXCHANGE_ID,
  exchangeBody,
  EXCHANGES,
  fakeExchangeService,
  REFUND_ADDRESS,
  refundPendingBody,
} from "@/test/fake-exchange-service";

import {
  answerApproval,
  createExchange,
  getEstimate,
  getExchange,
  getLimits,
  giveRefundAddress,
  listAssets,
  listPairs,
} from "./guest-api";

const BTC_ETH = { send: "BTC", receive: "ETH" } as const;

describe("guest API", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.unstubAllEnvs();
  });

  it("lists the Assets with their network and decimals", async () => {
    const result = await listAssets();

    expect(result).toEqual({
      ok: true,
      value: [
        { code: "BTC", network: "BITCOIN", decimals: 8 },
        { code: "ETH", network: "ETHEREUM", decimals: 18 },
        { code: "USDT", network: "ETHEREUM", decimals: 6 },
        { code: "USDC", network: "ETHEREUM", decimals: 6 },
      ],
    });
  });

  it("lists the pairs", async () => {
    const result = await listPairs();

    expect(result.ok && result.value).toHaveLength(12);
    expect(result.ok && result.value[0]).toEqual({ send: "BTC", receive: "ETH" });
  });

  it("calls the page's own origin when no address is configured", async () => {
    await listAssets();

    expect(service.requestsTo("/v1/guest/assets")[0]?.origin).toBe(window.location.origin);
  });

  it("calls the configured exchange-service address", async () => {
    vi.stubEnv("NEXT_PUBLIC_EXCHANGE_API_URL", "https://api.example.test");

    await listAssets();

    expect(service.requestsTo("/v1/guest/assets")[0]?.origin).toBe("https://api.example.test");
  });

  it("calls the guest route of an address configured with a trailing slash", async () => {
    vi.stubEnv("NEXT_PUBLIC_EXCHANGE_API_URL", "https://api.example.test/");

    await listAssets();

    expect(service.requestsTo("/v1/guest/assets")).toHaveLength(1);
  });

  it("asks for a pair's limits", async () => {
    const result = await getLimits(BTC_ETH);

    expect(result).toEqual({
      ok: true,
      value: { minimum: { value: "0.00010061", asset: "BTC" }, maximum: { value: "100", asset: "BTC" } },
    });
    expect(service.requestsTo("/v1/guest/limits")[0]?.search).toBe("?send=BTC&receive=ETH");
  });

  it("asks for an Estimate on the side the amount was entered", async () => {
    service.on("/v1/guest/estimates", () => ({
      status: 200,
      body: estimateBody("BTC", "ETH", "RECEIVE", "0.50306588", "10"),
    }));

    const result = await getEstimate({ pair: BTC_ETH, side: "RECEIVE", amount: "10" });

    expect(result).toEqual({
      ok: true,
      value: {
        side: "RECEIVE",
        sendAmount: { value: "0.50306588", asset: "BTC" },
        receiveAmount: { value: "10", asset: "ETH" },
        minimum: { value: "0.00010061", asset: "BTC" },
        maximum: { value: "100", asset: "BTC" },
      },
    });
    expect(service.requestsTo("/v1/guest/estimates")[0]?.search).toBe("?send=BTC&receive=ETH&side=RECEIVE&amount=10");
  });

  it("reports a refusal with exchange-service's code and message", async () => {
    service.on("/v1/guest/estimates", () =>
      apiError(400, "CSW-EXC-0010", "The amount to send is below the minimum of 0.00010061 BTC"),
    );

    const result = await getEstimate({ pair: BTC_ETH, side: "SEND", amount: "0.0001" });

    expect(result).toEqual({
      ok: false,
      failure: {
        kind: "refused",
        code: "CSW-EXC-0010",
        message: "The amount to send is below the minimum of 0.00010061 BTC",
      },
    });
  });

  it("reports an unavailable Venue as unavailable", async () => {
    service.on("/v1/guest/limits", () => apiError(503, "CSW-EXC-0012", "The Venue is unavailable"));

    const result = await getLimits(BTC_ETH);

    expect(result).toEqual({ ok: false, failure: { kind: "unavailable" } });
  });

  it("reports a server error as failed", async () => {
    service.on("/v1/guest/assets", () => apiError(500, "CSW-EXC-0500", "Internal Server Error"));

    const result = await listAssets();

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reports no answer as failed", async () => {
    service.on("/v1/guest/pairs", () => "no answer");

    const result = await listPairs();

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reports an answer missing a field as failed", async () => {
    service.on("/v1/guest/limits", () => ({ status: 200, body: { send: "BTC", receive: "ETH" } }));

    const result = await getLimits(BTC_ETH);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reports a refusal without an error body as failed", async () => {
    service.on("/v1/guest/limits", () => ({ status: 400, body: "not an error" }));

    const result = await getLimits(BTC_ETH);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reads an Exchange by its Exchange ID", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({
      ok: true,
      value: {
        exchangeId: EXCHANGE_ID,
        status: "WAITING",
        send: "BTC",
        receive: "ETH",
        side: "SEND",
        sendAmount: { value: "0.5", asset: "BTC" },
        receiveAmount: { value: "9.93905", asset: "ETH" },
        depositAddress: "bc1q-deposit",
        depositDeadline: "2026-12-03T14:05:00Z",
      },
    });
    expect(service.exchangeReads().map((url) => url.pathname)).toEqual([`${EXCHANGES}${EXCHANGE_ID}`]);
  });

  it("reads the deposit of an Exchange in Confirming", async () => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({ status: "CONFIRMING", deposit: depositBody() }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({
      ok: true,
      value: {
        exchangeId: EXCHANGE_ID,
        status: "CONFIRMING",
        send: "BTC",
        receive: "ETH",
        side: "SEND",
        sendAmount: { value: "0.5", asset: "BTC" },
        receiveAmount: { value: "9.93905", asset: "ETH" },
        depositAddress: "bc1q-deposit",
        depositDeadline: "2026-12-03T14:05:00Z",
        deposit: {
          transactionHash: "9f2c",
          amount: { value: "0.5", asset: "BTC" },
          confirmations: 1,
          requiredConfirmations: 2,
        },
      },
    });
  });

  it("reads an Exchange held in Verifying with its reason", async () => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({ status: "VERIFYING", verifyingReason: "DEPOSIT_SCREENING", deposit: depositBody() }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && [result.value.status, result.value.verifyingReason]).toEqual([
      "VERIFYING",
      "DEPOSIT_SCREENING",
    ]);
  });

  it("reads the Stage's own Status of an Exchange held in Verifying by an extra deposit", async () => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({ status: "VERIFYING", verifyingReason: "IRREGULAR_DEPOSIT", ownStatus: "SENDING" }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && [result.value.status, result.value.verifyingReason, result.value.ownStatus]).toEqual([
      "VERIFYING",
      "IRREGULAR_DEPOSIT",
      "SENDING",
    ]);
  });

  it("keeps a reason for Verifying the document does not list", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ status: "VERIFYING", verifyingReason: "KYC" }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.verifyingReason).toBe("KYC");
  });

  it("reads an Exchange waiting for an operator as delayed", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ status: "CONFIRMING", delayed: true }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.delayed).toBe(true);
  });

  it.each([false, undefined])("reads an Exchange whose delayed is %s as not delayed", async (delayed) => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ delayed }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && "delayed" in result.value).toBe(false);
  });

  it("reads a later deposit whose refund waits for an operator as delayed", async () => {
    const laterDeposit = { amount: { value: "0.3", asset: "BTC" }, receivedAt: "2026-12-10T10:16:30Z" };
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({ laterDeposits: [{ ...laterDeposit, state: "REFUNDING", delayed: true }] }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.laterDeposits).toEqual([{ ...laterDeposit, state: "REFUNDING", delayed: true }]);
  });

  it.each([false, undefined])("reads a later deposit whose delayed is %s as not delayed", async (delayed) => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({
        laterDeposits: [
          { amount: { value: "0.3", asset: "BTC" }, receivedAt: "2026-12-10T10:16:30Z", state: "REFUNDING", delayed },
        ],
      }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.laterDeposits?.map((deposit) => "delayed" in deposit)).toEqual([false]);
  });

  it("reads a refunded Exchange with its reason, the amount sent and the refund's hash", async () => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({
        status: "REFUNDED",
        failedReason: "AMOUNT_OUTSIDE_LIMITS",
        refund: { state: "REFUNDED", amount: { value: "0.4999", asset: "BTC" }, transactionHash: "0xrefund" },
      }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && [result.value.failedReason, result.value.refund]).toEqual([
      "AMOUNT_OUTSIDE_LIMITS",
      { state: "REFUNDED", amount: { value: "0.4999", asset: "BTC" }, transactionHash: "0xrefund" },
    ]);
  });

  it("reads a refund with nothing to send as its state alone", async () => {
    service.on(EXCHANGES, () => ({
      status: 200,
      body: exchangeBody({ status: "FAILED", refund: { state: "NOTHING_TO_REFUND" } }),
    }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.refund).toEqual({ state: "NOTHING_TO_REFUND" });
  });

  it("reports a refund with no state as failed", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ status: "FAILED", refund: {} }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reads an Exchange in Awaiting Approval with the new Estimate, its deadline and no answer yet", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: awaitingApprovalBody() }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.approval).toEqual({
      received: { value: "1", asset: "BTC" },
      receive: { value: "58700", asset: "USDT" },
      deadline: "2026-12-05T10:30:00Z",
    });
  });

  it("reads the answer given to a new Estimate", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: awaitingApprovalBody("DECLINED") }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.approval).toEqual({
      received: { value: "1", asset: "BTC" },
      receive: { value: "58700", asset: "USDT" },
      deadline: "2026-12-05T10:30:00Z",
      answer: "DECLINED",
    });
  });

  it("reads an Exchange with no approval as having none", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ status: "EXCHANGING" }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && "approval" in result.value).toBe(false);
  });

  it.each([
    ["received", { receive: { value: "58700", asset: "USDT" }, deadline: "2026-12-05T10:30:00Z" }],
    ["receive", { received: { value: "1", asset: "BTC" }, deadline: "2026-12-05T10:30:00Z" }],
    ["deadline", { received: { value: "1", asset: "BTC" }, receive: { value: "58700", asset: "USDT" } }],
  ])("reports an approval missing its %s as failed", async (_field, approval) => {
    service.on(EXCHANGES, () => ({ status: 200, body: awaitingApprovalBody(undefined, { approval }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reads an Exchange with no deposit as having none", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody() }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && "deposit" in result.value).toBe(false);
  });

  it("reads a deposit with no confirmations yet", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ deposit: depositBody({ confirmations: 0 }) }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.deposit?.confirmations).toBe(0);
  });

  it.each(["transactionHash", "amount", "confirmations", "requiredConfirmations"])(
    "reports a deposit missing %s as failed",
    async (field) => {
      service.on(EXCHANGES, () => ({
        status: 200,
        body: exchangeBody({ deposit: depositBody({ [field]: undefined }) }),
      }));

      const result = await getExchange(EXCHANGE_ID);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    },
  );

  it("keeps a Status the document does not list", async () => {
    service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ status: "ON_HOLD" }) }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result.ok && result.value.status).toBe("ON_HOLD");
  });

  it.each(["status", "depositAddress", "depositDeadline", "sendAmount", "receiveAmount", "exchangeId"])(
    "reports an Exchange missing %s as failed",
    async (field) => {
      service.on(EXCHANGES, () => ({ status: 200, body: exchangeBody({ [field]: undefined }) }));

      const result = await getExchange(EXCHANGE_ID);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    },
  );

  it("reports an unknown Exchange as not found", async () => {
    service.on(EXCHANGES, () => apiError(404, "CSW-EXC-0019", "No Exchange has this Exchange ID"));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({ ok: false, failure: { kind: "not found" } });
  });

  it("reports a 404 with another code of exchange-service's as failed, not as not found", async () => {
    service.on(EXCHANGES, () => apiError(404, "CSW-EXC-0003", "No route for this path"));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reports a 404 without exchange-service's error body as failed", async () => {
    service.on(EXCHANGES, () => ({ status: 404, body: "<html>Not Found</html>" }));

    const result = await getExchange(EXCHANGE_ID);

    expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
  });

  it("reports a request the caller aborted as aborted", async () => {
    const controller = new AbortController();
    controller.abort();

    const result = await getLimits(BTC_ETH, controller.signal);

    expect(result).toEqual({ ok: false, failure: { kind: "aborted" } });
  });

  describe("giving a Refund Address", () => {
    const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
    const KEY = "3f2a7c1e-5b4d-4a6e-9c8b-0d1e2f3a4b5c";

    it("posts the address and the action secret to the Exchange's route with the Idempotency-Key", async () => {
      await giveRefundAddress(EXCHANGE_ID, "bc1qrefund", SECRET, KEY);

      const [call] = service.callsTo(REFUND_ADDRESS);
      expect(call?.method).toBe("POST");
      expect(call?.headers.get("Idempotency-Key")).toBe(KEY);
      expect(call?.body).toEqual({ refundAddress: "bc1qrefund", actionSecret: SECRET });
    });

    it("returns the Exchange exchange-service answers, its refund under way", async () => {
      const result = await giveRefundAddress(EXCHANGE_ID, "bc1qrefund", SECRET, KEY);

      expect(result).toEqual({
        ok: true,
        value: expect.objectContaining({ status: "REFUND_PENDING", refund: { state: "REFUNDING" } }),
      });
    });

    it.each([
      [403, "CSW-EXC-0030", "The action secret does not allow acting on this Exchange"],
      [409, "CSW-EXC-0031", "This Exchange wants no Refund Address"],
      [400, "CSW-EXC-0016", "The Refund Address is not a valid BTC address"],
    ])("reports a %i refusal with exchange-service's code and message", async (status, code, message) => {
      service.on(REFUND_ADDRESS, () => apiError(status, code, message));

      const result = await giveRefundAddress(EXCHANGE_ID, "bc1qrefund", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "refused", code, message } });
    });

    it("reports an unavailable service as unavailable", async () => {
      service.on(REFUND_ADDRESS, () => apiError(503, "CSW-EXC-0020", "Service Unavailable"));

      const result = await giveRefundAddress(EXCHANGE_ID, "bc1qrefund", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "unavailable" } });
    });

    it("reports an answer that is not an Exchange as failed", async () => {
      service.on(REFUND_ADDRESS, () => ({ status: 200, body: refundPendingBody("REFUNDING", { status: undefined }) }));

      const result = await giveRefundAddress(EXCHANGE_ID, "bc1qrefund", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    });
  });

  describe("answering a new Estimate", () => {
    const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
    const KEY = "7c1e3f2a-4b5d-4e6a-8c9b-1d0e2f3a4b5c";

    it.each(["APPROVE", "DECLINE"] as const)(
      "posts %s and the action secret to the Exchange's route with the Idempotency-Key",
      async (answer) => {
        await answerApproval(EXCHANGE_ID, answer, SECRET, KEY);

        const [call] = service.callsTo(APPROVAL);
        expect(call && [call.method, call.headers.get("Idempotency-Key"), call.body]).toEqual([
          "POST",
          KEY,
          { answer, actionSecret: SECRET },
        ]);
      },
    );

    it("returns the Exchange exchange-service answers, with the answer on file", async () => {
      const result = await answerApproval(EXCHANGE_ID, "APPROVE", SECRET, KEY);

      expect(result).toEqual({
        ok: true,
        value: expect.objectContaining({
          status: "AWAITING_APPROVAL",
          approval: {
            received: { value: "1", asset: "BTC" },
            receive: { value: "58700", asset: "USDT" },
            deadline: "2026-12-05T10:30:00Z",
            answer: "APPROVED",
          },
        }),
      });
    });

    it.each([
      [403, "CSW-EXC-0030", "The action secret does not allow acting on this Exchange"],
      [409, "CSW-EXC-0032", "This Exchange waits for no answer"],
      [422, "CSW-EXC-0018", "The Idempotency-Key was used with another answer"],
    ])("reports a %i refusal with exchange-service's code and message", async (status, code, message) => {
      service.on(APPROVAL, () => apiError(status, code, message));

      const result = await answerApproval(EXCHANGE_ID, "APPROVE", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "refused", code, message } });
    });

    it("reports an unavailable service as unavailable", async () => {
      service.on(APPROVAL, () => apiError(503, "CSW-EXC-0020", "Service Unavailable"));

      const result = await answerApproval(EXCHANGE_ID, "APPROVE", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "unavailable" } });
    });

    it("reports no answer as failed", async () => {
      service.on(APPROVAL, () => "no answer");

      const result = await answerApproval(EXCHANGE_ID, "APPROVE", SECRET, KEY);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    });
  });

  describe("creating an Exchange", () => {
    const ATTEMPT = {
      idempotencyKey: "0f8fad5b-d9cb-469f-a165-70867728950e",
      actionSecret: "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
    };
    const REQUEST = { pair: BTC_ETH, side: "SEND", amount: "0.5", recipientAddress: "0xRecipient" } as const;
    const EXCHANGE = {
      exchangeId: EXCHANGE_ID,
      status: "WAITING",
      ...BTC_ETH,
      side: "SEND",
      sendAmount: { value: "0.5", asset: "BTC" },
      receiveAmount: { value: "9.93905", asset: "ETH" },
      depositAddress: "bc1q-deposit",
      depositDeadline: "2026-12-03T14:05:00Z",
    };

    it("posts the request with the idempotency key and the action secret", async () => {
      await createExchange({ ...REQUEST, refundAddress: "bc1qrefund", email: "guest@example.com" }, ATTEMPT);

      const [call] = service.callsTo("/v1/guest/exchanges");
      expect(call?.method).toBe("POST");
      expect(call?.headers.get("Idempotency-Key")).toBe(ATTEMPT.idempotencyKey);
      expect(call?.body).toEqual({
        send: "BTC",
        receive: "ETH",
        side: "SEND",
        amount: "0.5",
        recipientAddress: "0xRecipient",
        refundAddress: "bc1qrefund",
        email: "guest@example.com",
        actionSecret: ATTEMPT.actionSecret,
      });
    });

    it("leaves out a Refund Address and an email that were not given", async () => {
      await createExchange({ ...REQUEST, refundAddress: "", email: "" }, ATTEMPT);

      expect(service.callsTo("/v1/guest/exchanges")[0]?.body).toEqual({
        send: "BTC",
        receive: "ETH",
        side: "SEND",
        amount: "0.5",
        recipientAddress: "0xRecipient",
        actionSecret: ATTEMPT.actionSecret,
      });
    });

    it("returns the created Exchange", async () => {
      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({ ok: true, value: EXCHANGE });
    });

    it("returns the Exchange of a replay answered 200 the same way", async () => {
      service.on("/v1/guest/exchanges", () => ({ status: 200, body: exchangeBody() }));

      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({ ok: true, value: EXCHANGE });
    });

    it("reports an answer missing the Deposit Address as failed", async () => {
      service.on("/v1/guest/exchanges", () => ({ status: 201, body: exchangeBody({ depositAddress: undefined }) }));

      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    });

    it("reports an unavailable service as unavailable", async () => {
      service.on("/v1/guest/exchanges", () => apiError(503, "CSW-EXC-0020", "Service Unavailable"));

      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({ ok: false, failure: { kind: "unavailable" } });
    });

    it("reports no answer as failed", async () => {
      service.on("/v1/guest/exchanges", () => "no answer");

      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({ ok: false, failure: { kind: "failed" } });
    });

    it("reports a malformed request with the fields exchange-service named", async () => {
      service.on("/v1/guest/exchanges", () =>
        apiError(400, "CSW-EXC-0001", "The request is invalid", { email: ["must be a well-formed email address"] }),
      );

      const result = await createExchange(REQUEST, ATTEMPT);

      expect(result).toEqual({
        ok: false,
        failure: { kind: "refused", code: "CSW-EXC-0001", message: "The request is invalid", fields: ["email"] },
      });
    });
  });
});
