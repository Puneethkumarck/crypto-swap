"""A stand-in for the Binance endpoints venue-service calls, for laptop runs only.

Binance's Spot testnet has no /sapi wallet endpoints, so venue-service cannot run against it.
This stub answers every call venue-service makes:

- Prices, symbol filters, trade fees and withdrawal fees come from the tables below.
- Deposit addresses are the funding addresses the operator chooses (STUB_ETH_FUNDING_ADDRESS,
  STUB_BTC_FUNDING_ADDRESS); real testnet coins swept there stay with the operator.
- A deposit's amount is read from the chain by its transaction hash (STUB_ETH_RPC_URL), so the
  credited amount is what custody-service really sent. A multisig send is read from the balance
  change in its block, which a public RPC serves for about 128 blocks; the amount is kept after the
  first read.
- Orders fill at the table price, and are remembered by client order ID for the order query and
  the trades read.
- With STUB_CAPTURE_FILE set, every call and its answer is appended there as one JSON line.
- Withdrawals are remembered by withdrawOrderId and complete after STUB_WITHDRAW_SECONDS with a
  made-up transaction hash: nothing is sent on chain.

GET /__stub/config shows the switches; POST /__stub/config with a JSON object changes them while
the stub runs (fill_ratio, reject_orders, withdraw_status, withdraw_seconds,
deposit_confirmations). Signatures and API keys are not checked.

Standard library only; run with `python3 -I stub.py`.
"""

import hashlib
import json
import logging
import os
import threading
import time
import urllib.request
from decimal import ROUND_DOWN, Decimal
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

log = logging.getLogger("binance-stub")

TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"

# symbol: base, quote, price, step size, minimum notional (in quote), maximum notional (in quote)
MARKETS = {
    "BTCUSDT": ("BTC", "USDT", "100000", "0.00001", "5", "9000000"),
    "ETHUSDT": ("ETH", "USDT", "3500", "0.0001", "5", "9000000"),
    "ETHBTC": ("ETH", "BTC", "0.035", "0.0001", "0.0001", "100"),
    "BTCUSDC": ("BTC", "USDC", "100000", "0.00001", "5", "9000000"),
    "ETHUSDC": ("ETH", "USDC", "3500", "0.0001", "5", "9000000"),
    "USDCUSDT": ("USDC", "USDT", "1", "1", "5", "9000000"),
}
TAKER_COMMISSION = Decimal("0.001")
# coin: (network, withdrawal fee in the coin)
WITHDRAW_FEES = {
    "BTC": ("BTC", "0.0002"),
    "ETH": ("ETH", "0.0005"),
    "USDT": ("ETH", "2"),
    "USDC": ("ETH", "2"),
}
TOKEN_DECIMALS = {"USDT": 6, "USDC": 6}


def env_decimal(name, default):
    return Decimal(os.environ.get(name, default))


CONFIG = {
    "fill_ratio": str(env_decimal("STUB_FILL_RATIO", "1")),
    "reject_orders": os.environ.get("STUB_REJECT_ORDERS", "false") == "true",
    "withdraw_status": int(os.environ.get("STUB_WITHDRAW_STATUS", "6")),
    "withdraw_seconds": int(os.environ.get("STUB_WITHDRAW_SECONDS", "20")),
    "deposit_confirmations": int(os.environ.get("STUB_DEPOSIT_CONFIRMATIONS", "2")),
}
FUNDING = {
    "ETH": os.environ.get("STUB_ETH_FUNDING_ADDRESS", ""),
    "BTC": os.environ.get("STUB_BTC_FUNDING_ADDRESS", ""),
}
RPC_URL = os.environ.get("STUB_ETH_RPC_URL", "https://ethereum-hoodi-rpc.publicnode.com")
# Every call and its answer, one JSON object a line, for test evidence. Empty: nothing is written.
CAPTURE_FILE = os.environ.get("STUB_CAPTURE_FILE", "")

lock = threading.Lock()
orders = {}  # clientOrderId -> order answer
next_order_id = [1000]
withdrawals = {}  # withdrawOrderId -> record
# (coin, txId) -> (amount, block): a public RPC serves balances only for recent blocks, so an amount
# read once is kept and later polls need no history.
deposits = {}


def price_of(symbol):
    return env_decimal("STUB_PRICE_" + symbol, MARKETS[symbol][2])


def plain(value):
    text = format(value.normalize(), "f")
    return text if text != "-0" else "0"


def error(code, message, status=400):
    return status, {"code": code, "msg": message}


def ticker(query):
    symbol = query.get("symbol", "")
    if symbol not in MARKETS:
        return error(-1121, "Invalid symbol.")
    return 200, {"symbol": symbol, "price": plain(price_of(symbol))}


def exchange_info(query):
    symbol = query.get("symbol", "")
    if symbol not in MARKETS:
        return error(-1121, "Invalid symbol.")
    base, quote, _, step, min_notional, max_notional = MARKETS[symbol]
    return 200, {
        "symbols": [{
            "symbol": symbol,
            "status": "TRADING",
            "baseAsset": base,
            "quoteAsset": quote,
            "filters": [
                {"filterType": "LOT_SIZE", "minQty": step, "maxQty": "9000", "stepSize": step},
                {"filterType": "NOTIONAL", "minNotional": min_notional, "maxNotional": max_notional,
                 "applyMinToMarket": True},
            ],
        }],
    }


def trade_fee(query):
    symbol = query.get("symbol", "")
    if symbol not in MARKETS:
        return error(-1121, "Invalid symbol.")
    commission = plain(TAKER_COMMISSION)
    return 200, [{"symbol": symbol, "makerCommission": commission, "takerCommission": commission}]


def capital_config(_query):
    return 200, [
        {"coin": coin, "networkList": [{"network": network, "withdrawFee": fee}]}
        for coin, (network, fee) in WITHDRAW_FEES.items()
    ]


def deposit_address(query):
    coin, network = query.get("coin", ""), query.get("network", "")
    address = FUNDING.get(network, "")
    if coin not in WITHDRAW_FEES or WITHDRAW_FEES[coin][0] != network:
        return error(-4018, "Coin %s is not available on network %s." % (coin, network))
    if not address:
        return error(-9000, "The stub has no funding address for network %s." % network)
    return 200, {"address": address, "coin": coin, "tag": "", "url": ""}


def rpc(method, *params):
    body = json.dumps({"jsonrpc": "2.0", "id": 1, "method": method, "params": list(params)}).encode()
    request = urllib.request.Request(RPC_URL, data=body, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=10) as answer:
        reply = json.load(answer)
    if "error" in reply:
        raise RuntimeError("%s failed: %s" % (method, reply["error"]))
    return reply.get("result")


def received_in(receipt, coin, funding):
    """The amount of coin the funding address received in the transaction, or None."""
    if coin in TOKEN_DECIMALS:
        padded = "0x" + funding[2:].lower().rjust(64, "0")
        total = sum(int(entry["data"], 16) for entry in receipt.get("logs", [])
                    if len(entry.get("topics", [])) == 3 and entry["topics"][0] == TRANSFER_TOPIC
                    and entry["topics"][2].lower() == padded)
        return Decimal(total).scaleb(-TOKEN_DECIMALS[coin]) if total else None
    transaction = rpc("eth_getTransactionByHash", receipt["transactionHash"])
    if transaction and (transaction.get("to") or "").lower() == funding.lower() and int(transaction["value"], 16):
        return Decimal(int(transaction["value"], 16)).scaleb(-18)
    # A multisig wallet sends Ether by an internal call, so read the balance change in that block.
    block = int(receipt["blockNumber"], 16)
    after = int(rpc("eth_getBalance", funding, hex(block)), 16)
    before = int(rpc("eth_getBalance", funding, hex(block - 1)), 16)
    return Decimal(after - before).scaleb(-18) if after > before else None


def deposit_history(query):
    coin, tx_id = query.get("coin", ""), query.get("txId", "")
    funding = FUNDING["ETH"]
    if coin not in ("ETH", "USDT", "USDC") or not funding or not tx_id:
        return 200, []
    try:
        with lock:
            known = deposits.get((coin, tx_id.lower()))
        if known is None:
            receipt = rpc("eth_getTransactionReceipt", tx_id)
            if not receipt or receipt.get("status") != "0x1":
                return 200, []
            amount = received_in(receipt, coin, funding)
            if amount is None:
                return 200, []
            known = (amount, int(receipt["blockNumber"], 16))
            with lock:
                deposits[(coin, tx_id.lower())] = known
        amount, block = known
        confirmations = int(rpc("eth_blockNumber"), 16) - block + 1
    except (OSError, RuntimeError, ValueError, KeyError) as failure:
        log.warning("Reading deposit %s from the chain failed (a public RPC keeps balances for about 128 blocks; "
                    "set STUB_ETH_RPC_URL to an archive node for older ones): %s", tx_id, failure)
        return 500, {"code": -1001, "msg": "Internal error; unable to process your request. Please try again."}
    status = 1 if confirmations >= CONFIG["deposit_confirmations"] else 0
    return 200, [{"coin": coin, "network": "ETH", "txId": tx_id, "status": status, "amount": plain(amount),
                  "address": funding, "insertTime": int(time.time() * 1000)}]


def new_order(query):
    symbol, side = query.get("symbol", ""), query.get("side", "")
    client_order_id = query.get("newClientOrderId", "")
    if symbol not in MARKETS:
        return error(-1121, "Invalid symbol.")
    if CONFIG["reject_orders"]:
        return error(-2010, "Account has insufficient balance for requested action.")
    with lock:
        if client_order_id in orders:
            return error(-2010, "Duplicate order sent.")
    base, quote, *_ = MARKETS[symbol]
    price = price_of(symbol)
    step = Decimal(MARKETS[symbol][3])
    ratio = Decimal(CONFIG["fill_ratio"])
    if side == "SELL":
        offered = Decimal(query.get("quantity", "0"))
        executed = (offered * ratio / step).to_integral_value(ROUND_DOWN) * step
        quote_quantity = (executed * price).quantize(Decimal("0.00000001"), ROUND_DOWN)
        commission, commission_asset = quote_quantity * TAKER_COMMISSION, quote
    else:
        offered_quote = Decimal(query.get("quoteOrderQty", "0"))
        executed = (offered_quote * ratio / price / step).to_integral_value(ROUND_DOWN) * step
        quote_quantity = (executed * price).quantize(Decimal("0.00000001"), ROUND_DOWN)
        offered = (offered_quote / price / step).to_integral_value(ROUND_DOWN) * step
        commission, commission_asset = executed * TAKER_COMMISSION, base
    commission = commission.quantize(Decimal("0.00000001"), ROUND_DOWN)
    with lock:
        next_order_id[0] += 1
        order = {
            "symbol": symbol,
            "orderId": next_order_id[0],
            "clientOrderId": client_order_id,
            "transactTime": int(time.time() * 1000),
            "price": "0",
            "origQty": plain(offered),
            "executedQty": plain(executed),
            "cummulativeQuoteQty": plain(quote_quantity),
            "status": "FILLED" if executed >= offered else "EXPIRED",
            "type": "MARKET",
            "side": side,
            "fills": [] if executed == 0 else [{"price": plain(price), "qty": plain(executed),
                                                "commission": plain(commission),
                                                "commissionAsset": commission_asset}],
        }
        orders[client_order_id] = order
    log.info("Order %s %s %s executed=%s quote=%s status=%s", client_order_id, side, symbol,
             order["executedQty"], order["cummulativeQuoteQty"], order["status"])
    return 200, order


def query_order(query):
    with lock:
        order = orders.get(query.get("origClientOrderId", ""))
    if order is None or order["symbol"] != query.get("symbol"):
        return error(-2013, "Order does not exist.")
    return 200, {key: value for key, value in order.items() if key != "fills"}


def my_trades(query):
    order_id = int(query.get("orderId", "0"))
    with lock:
        found = [order for order in orders.values() if order["orderId"] == order_id]
    return 200, [{"orderId": order_id, "qty": fill["qty"], "commission": fill["commission"],
                  "commissionAsset": fill["commissionAsset"]} for order in found for fill in order["fills"]]


def withdraw(query):
    coin, withdraw_order_id = query.get("coin", ""), query.get("withdrawOrderId", "")
    if coin not in WITHDRAW_FEES or WITHDRAW_FEES[coin][0] != query.get("network"):
        return error(-4018, "Coin %s is not available on network %s." % (coin, query.get("network")))
    with lock:
        record = withdrawals.get(withdraw_order_id)
        if record is None:
            record = {
                "id": hashlib.sha256(withdraw_order_id.encode()).hexdigest()[:32],
                "withdrawOrderId": withdraw_order_id,
                "coin": coin,
                "network": query.get("network"),
                "address": query.get("address", ""),
                "amount": query.get("amount", "0"),
                "transactionFee": WITHDRAW_FEES[coin][1],
                "appliedAt": time.time(),
            }
            withdrawals[withdraw_order_id] = record
    log.info("Withdrawal %s of %s %s to %s (not sent on chain)", withdraw_order_id, record["amount"], coin,
             record["address"])
    return 200, {"id": record["id"]}


def withdraw_history(query):
    with lock:
        record = withdrawals.get(query.get("withdrawOrderId", ""))
    if record is None or record["coin"] != query.get("coin"):
        return 200, []
    done = time.time() - record["appliedAt"] >= CONFIG["withdraw_seconds"]
    status = CONFIG["withdraw_status"] if done else 4
    answer = {key: value for key, value in record.items() if key != "appliedAt"}
    answer["status"] = status
    answer["txId"] = "0x" + hashlib.sha256(record["id"].encode()).hexdigest() if status == 6 else ""
    return 200, [answer]


ROUTES = {
    ("GET", "/api/v3/ticker/price"): ticker,
    ("GET", "/api/v3/exchangeInfo"): exchange_info,
    ("GET", "/sapi/v1/asset/tradeFee"): trade_fee,
    ("GET", "/sapi/v1/capital/config/getall"): capital_config,
    ("GET", "/sapi/v1/capital/deposit/address"): deposit_address,
    ("GET", "/sapi/v1/capital/deposit/hisrec"): deposit_history,
    ("POST", "/api/v3/order"): new_order,
    ("GET", "/api/v3/order"): query_order,
    ("GET", "/api/v3/myTrades"): my_trades,
    ("POST", "/sapi/v1/capital/withdraw/apply"): withdraw,
    ("GET", "/sapi/v1/capital/withdraw/history"): withdraw_history,
}


class Handler(BaseHTTPRequestHandler):
    server_version = "binance-stub"

    def do_GET(self):
        self.handle_call("GET")

    def do_POST(self):
        self.handle_call("POST")

    def handle_call(self, method):
        url = urlparse(self.path)
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length).decode() if length else ""
        if url.path == "/__stub/config":
            self.config(method, body)
            return
        query = {key: values[-1] for key, values in parse_qs(url.query).items()}
        if body and "json" not in (self.headers.get("Content-Type") or ""):
            query.update({key: values[-1] for key, values in parse_qs(body).items()})
        route = ROUTES.get((method, url.path))
        if route is None:
            self.reply(404, {"code": -1, "msg": "The stub does not serve %s %s." % (method, url.path)})
            return
        status, answer = route(query)
        self.capture(method, url.path, query, status, answer)
        self.reply(status, answer)

    def capture(self, method, path, query, status, answer):
        if not CAPTURE_FILE:
            return
        request = {key: value for key, value in query.items() if key not in ("signature", "timestamp", "recvWindow")}
        line = json.dumps({"at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()), "method": method, "path": path,
                           "request": request, "status": status, "response": answer})
        with lock, open(CAPTURE_FILE, "a", encoding="utf-8") as out:
            out.write(line + "\n")

    def config(self, method, body):
        if method == "POST":
            changes = json.loads(body or "{}")
            unknown = set(changes) - set(CONFIG)
            if unknown:
                self.reply(400, {"error": "unknown switches: " + ", ".join(sorted(unknown))})
                return
            with lock:
                CONFIG.update(changes)
            log.info("Switches changed: %s", changes)
        self.reply(200, {"switches": CONFIG, "funding": FUNDING, "rpc": RPC_URL})

    def reply(self, status, answer):
        payload = json.dumps(answer).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, fmt, *args):
        log.debug(fmt, *args)


def main():
    logging.basicConfig(level=os.environ.get("STUB_LOG_LEVEL", "INFO"),
                        format="%(asctime)s %(levelname)s %(message)s")
    port = int(os.environ.get("STUB_PORT", "8090"))
    if not FUNDING["ETH"]:
        log.warning("STUB_ETH_FUNDING_ADDRESS is not set: deposit addresses for ETH, USDT and USDC are refused")
    log.info("Binance stub on port %d, deposits read from %s", port, RPC_URL)
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()


if __name__ == "__main__":
    main()
