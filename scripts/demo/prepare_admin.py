#!/usr/bin/env python3
"""Work for the Admin Console demo, which the Android app cannot create itself (it has no Safe Payment screen).

    python scripts/demo/prepare_admin.py

Run once after `nearby_demo.py restore`. With the two demo accounts it leaves:
  1. an open report about the buyer           -> /reports
  2. a paid Safe Payment trade in dispute     -> /disputes
  3. a payout that is due to the seller       -> /finance

Demo database only: it sets the 24-hour payout lock to 0 so the payout is due at once.
`nearby_demo.py restore` undoes everything. See docs/demo/main-flows-demo.md.
"""

from __future__ import annotations

import sys
import time

import nearby_demo as demo
import sandbox_pay
from nearby_demo import call, step


def paid_trade(seller: str, buyer: str, title: str, price: int) -> str:
    """Listing, offer, accept and a Safe Payment confirmed by a signed sandbox callback."""
    listing = demo.post_listing(seller, demo.area_of(seller), demo.UIT, title, "Tin dùng để demo thanh toán an toàn",
                                price, "USED", "xe-dap.jpg")
    trade = call("POST", "/transactions", buyer, {"listingId": listing, "price": price})["summary"]["id"]
    call("POST", f"/transactions/{trade}/accept", seller, {"version": 0})
    sandbox_pay.pay(buyer, trade)
    return trade


def main() -> int:
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8")
    try:
        demo.wait_for_backend()
        seller, buyer = demo.login("seller"), demo.login("buyer")

        buyer_id = call("GET", "/users/me", buyer)["id"]
        reason = call("GET", "/report-reasons", seller, query={"targetType": "USER"})[0]["id"]
        call("POST", "/reports", seller, {"targetType": "USER", "targetId": buyer_id, "reasonId": reason,
                                          "description": "Người mua nhắn tin thiếu lịch sự"})
        step("Báo cáo về người mua: chờ xử lý ở /reports")

        disputed = paid_trade(seller, buyer, "Tai nghe Bluetooth", 200_000)
        call("POST", "/disputes", buyer, {"type": "PAYMENT", "transactionId": disputed, "reasonCode": "NOT_AS_DESCRIBED",
                                          "description": "Tai nghe không đúng mô tả"})
        step("Giao dịch 200.000 đ đã trả tiền, đang tranh chấp: chờ xử lý ở /disputes")

        demo.sql("UPDATE app_parameters SET value = '0' WHERE key = 'payment.payout_lock_hours_after_change'")
        bank = call("GET", "/banks", seller)[0]["bin"]
        call("PUT", "/users/me/payout-account", seller, {
            "bankBin": bank, "accountNumber": "1234567890", "accountHolderName": "NGUYEN VAN DEMO",
            "password": demo.ACCOUNTS["seller"]["password"]})
        sold = paid_trade(seller, buyer, "Bàn phím cơ", 500_000)
        for token, action in ((seller, "confirm-handover"), (buyer, "confirm-receipt")):
            version = call("GET", f"/transactions/{sold}", token)["version"]
            call("POST", f"/transactions/{sold}/{action}", token, {"version": version})
        time.sleep(2)  # the payout is created from the completion event
        if demo.sql("SELECT count(*) FROM payouts") == "0":
            raise demo.DemoError("Chưa có khoản chi trả nào được tạo")
        step("Khoản chi trả 500.000 đ cho người bán: chờ gom lô ở /finance")
    except demo.DemoError as error:
        print(f"LỖI: {error}", file=sys.stderr)
        return 1
    print("Xong. Mở Admin Web để xử lý.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
