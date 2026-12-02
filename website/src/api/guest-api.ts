import {
  assets,
  estimate,
  exchange,
  limits,
  pairs,
  type AssetResponse,
  type CryptoAmountResponse,
  type EstimateResponse,
  type ExchangeResponse,
} from "./generated";

// The website's only door to exchange-service: the generated client (ADR-0010), with every optional field
// of the OpenAPI document narrowed to what the pages need. An answer missing a field is a failed answer.

export type AssetCode = NonNullable<AssetResponse["asset"]>;
export type Network = NonNullable<AssetResponse["network"]>;
export type Side = NonNullable<EstimateResponse["side"]>;

export type Asset = { code: AssetCode; network: Network; decimals: number };
export type Pair = { send: AssetCode; receive: AssetCode };
export type CryptoAmount = { value: string; asset: AssetCode };
export type Limits = { minimum: CryptoAmount; maximum: CryptoAmount };
export type Estimate = Limits & { side: Side; sendAmount: CryptoAmount; receiveAmount: CryptoAmount };
export type EstimateQuery = { pair: Pair; side: Side; amount: string };
export type KnownStatus = NonNullable<ExchangeResponse["status"]>;
// The Status is not checked against the document's enum, so a Status added to exchange-service first is
// shown by its own name rather than failing the read.
export type Exchange = Pair & {
  exchangeId: string;
  status: string;
  side: Side;
  sendAmount: CryptoAmount;
  receiveAmount: CryptoAmount;
  depositAddress: string;
  depositDeadline: string;
};

export type Failure =
  | { kind: "refused"; code: string; message: string }
  | { kind: "not found" }
  | { kind: "unavailable" }
  | { kind: "failed" }
  | { kind: "aborted" };
export type Result<T> = { ok: true; value: T } | { ok: false; failure: Failure };

type Answer = { data?: unknown; error?: unknown; response?: Response };

const NOT_FOUND = 404;
// The one answer that says no Exchange has the Exchange ID. exchange-service answers other 404s in the same body,
// such as a route it does not have, and those say nothing about the Exchange.
const UNKNOWN_EXCHANGE = "CSW-EXC-0019";
const SERVICE_UNAVAILABLE = 503;
const FAILED: Result<never> = { ok: false, failure: { kind: "failed" } };

// Empty means the page's own origin, which serves both the website and exchange-service's /v1/guest/** (ADR-0023).
// Set it only in local development, where they run on different ports.
function baseUrl(): string {
  return (process.env.NEXT_PUBLIC_EXCHANGE_API_URL || window.location.origin).replace(/\/+$/, "");
}

export async function listAssets(signal?: AbortSignal): Promise<Result<Asset[]>> {
  const answer = await assets({ baseUrl: baseUrl(), signal });
  return read(answer, signal, (data) => listOf(data, toAsset));
}

export async function listPairs(signal?: AbortSignal): Promise<Result<Pair[]>> {
  const answer = await pairs({ baseUrl: baseUrl(), signal });
  return read(answer, signal, (data) => listOf(data, (item) => toPair(item as Partial<Pair>)));
}

export async function getLimits(pair: Pair, signal?: AbortSignal): Promise<Result<Limits>> {
  const answer = await limits({ baseUrl: baseUrl(), signal, query: pair });
  return read(answer, signal, (data) => toLimits(data as Partial<Limits>));
}

export async function getEstimate(query: EstimateQuery, signal?: AbortSignal): Promise<Result<Estimate>> {
  const answer = await estimate({
    baseUrl: baseUrl(),
    signal,
    query: { send: query.pair.send, receive: query.pair.receive, side: query.side, amount: query.amount },
  });
  return read(answer, signal, (data) => toEstimate(data as EstimateResponse));
}

export async function getExchange(exchangeId: string, signal?: AbortSignal): Promise<Result<Exchange>> {
  const answer = await exchange({ baseUrl: baseUrl(), signal, path: { exchangeId } });
  return read(answer, signal, (data) => toExchange(data as ExchangeResponse | undefined));
}

function read<T>(answer: Answer, signal: AbortSignal | undefined, narrow: (data: unknown) => T | undefined): Result<T> {
  if (signal?.aborted) {
    return { ok: false, failure: { kind: "aborted" } };
  }
  const { response } = answer;
  if (!response) {
    return FAILED;
  }
  if (response.ok) {
    const value = narrow(answer.data);
    return value === undefined ? FAILED : { ok: true, value };
  }
  if (response.status === SERVICE_UNAVAILABLE) {
    return { ok: false, failure: { kind: "unavailable" } };
  }
  const error = answer.error as { code?: unknown; message?: unknown } | undefined;
  if (typeof error?.code !== "string" || typeof error.message !== "string") {
    // An error without exchange-service's body, such as a 404 from a proxy or a page in between, says
    // nothing about what was asked: not even whether the Exchange exists.
    return FAILED;
  }
  if (response.status === NOT_FOUND) {
    // Telling a Guest who may have deposited that their Exchange does not exist is worse than trying again.
    return error.code === UNKNOWN_EXCHANGE ? { ok: false, failure: { kind: "not found" } } : FAILED;
  }
  if (response.status < 500) {
    return { ok: false, failure: { kind: "refused", code: error.code, message: error.message } };
  }
  return FAILED;
}

function listOf<T>(data: unknown, narrow: (item: unknown) => T | undefined): T[] | undefined {
  if (!Array.isArray(data)) {
    return undefined;
  }
  const items = data.map(narrow);
  return items.every((item) => item !== undefined) ? (items as T[]) : undefined;
}

function toAsset(item: unknown): Asset | undefined {
  const { asset, network, decimals } = (item ?? {}) as AssetResponse;
  return asset && network && decimals !== undefined ? { code: asset, network, decimals } : undefined;
}

function toPair(item: Partial<Pair> | undefined): Pair | undefined {
  return item?.send && item.receive ? { send: item.send, receive: item.receive } : undefined;
}

function toAmount(amount: CryptoAmountResponse | undefined): CryptoAmount | undefined {
  return amount?.value && amount.asset ? { value: amount.value, asset: amount.asset } : undefined;
}

function toLimits(data: { minimum?: CryptoAmountResponse; maximum?: CryptoAmountResponse } | undefined) {
  const minimum = toAmount(data?.minimum);
  const maximum = toAmount(data?.maximum);
  return minimum && maximum ? { minimum, maximum } : undefined;
}

function toEstimate(data: EstimateResponse | undefined): Estimate | undefined {
  const bounds = toLimits(data);
  const sendAmount = toAmount(data?.sendAmount);
  const receiveAmount = toAmount(data?.receiveAmount);
  return bounds && data?.side && sendAmount && receiveAmount
    ? { side: data.side, sendAmount, receiveAmount, ...bounds }
    : undefined;
}

function toExchange(data: ExchangeResponse | undefined): Exchange | undefined {
  const pair = toPair(data);
  const sendAmount = toAmount(data?.sendAmount);
  const receiveAmount = toAmount(data?.receiveAmount);
  if (!data?.exchangeId || !data.status || !data.side || !data.depositAddress || !data.depositDeadline) {
    return undefined;
  }
  return pair && sendAmount && receiveAmount
    ? {
        exchangeId: data.exchangeId,
        status: data.status,
        ...pair,
        side: data.side,
        sendAmount,
        receiveAmount,
        depositAddress: data.depositAddress,
        depositDeadline: data.depositDeadline,
      }
    : undefined;
}
