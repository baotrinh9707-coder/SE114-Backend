#!/usr/bin/env python3
"""Pay the demo buyer's newest accepted trade with Safe Payment (SANDBOX provider, no real money).

    python scripts/demo/sandbox_pay.py

The Android app has no Safe Payment screen yet. In the demo the offer and the acceptance happen in
the app, this command plays the payment page, and the app then shows the payment as held.
See docs/demo/app-demo-guide.md.
"""

from __future__ import annotations

import hashlib
import hmac
import json
import re
import sys
import urllib.request
import uuid

import nearby_demo as demo
from nearby_demo import call


def sandbox_secret() -> str:
    text = (demo.ROOT / ".env").read_text("utf-8")
    found = re.search(r"^PAYMENT_SANDBOX_SECRET=(.*?)\s*$", text, flags=re.M)
    if not found or not found[1]:
        raise demo.DemoError("Thiếu PAYMENT_SANDBOX_SECRET trong .env")
    return found[1]


def pay(buyer: str, trade: str) -> dict:
    """Choose Safe Payment, start it, and confirm it with a signed provider callback."""
    version = call("GET", f"/transactions/{trade}/payment-options", buyer)["transactionVersion"]
    call("PUT", f"/transactions/{trade}/payment-method", buyer, {"method": "SAFE_PAYMENT", "version": version})
    started = call("POST", f"/transactions/{trade}/payments/safe", buyer, {})
    payment = f"/payments/{started['paymentId']}"
    body = json.dumps({"orderId": call("GET", payment, buyer)["paymentCode"], "transactionNo": f"SBX-{uuid.uuid4().hex}",
                       "amount": started["total"], "status": "PAID"}).encode()
    request = urllib.request.Request(demo.API + "/payments/webhooks/sandbox", data=body, method="POST")
    request.add_header("Content-Type", "application/json")
    request.add_header("X-Sandbox-Signature", hmac.new(sandbox_secret().encode(), body, hashlib.sha256).hexdigest())
    urllib.request.urlopen(request, timeout=30).close()
    status = call("GET", payment, buyer)["summary"]["status"]
    if status != "SUCCEEDED_HELD":
        raise demo.DemoError(f"Thanh toán sandbox: {status}")
    return started


def main() -> int:
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8")
    try:
        buyer = demo.login("buyer")
        trades = call("GET", "/transactions", buyer, query={"role": "BUYER"})["items"]
        unpaid = [t for t in trades if t["status"] == "ACCEPTED" and t["paymentStatus"] == "NONE"]
        if not unpaid:
            raise demo.DemoError("Người mua chưa có giao dịch nào đã được chấp nhận và chưa trả tiền")
        paid = pay(buyer, max(unpaid, key=lambda t: t["createdAt"])["id"])
    except demo.DemoError as error:
        print(f"LỖI: {error}", file=sys.stderr)
        return 1
    print(f"Đã trả {paid['total']:,} đ qua SANDBOX (gồm phí {paid['fee']:,} đ). Tiền đang được giữ hộ.".replace(",", "."))
    return 0


if __name__ == "__main__":
    sys.exit(main())
