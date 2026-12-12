#!/usr/bin/env python3
"""Probe Deriv endpoints for a symbol: is it in active_symbols, and does ticks_history serve candles?

Used before adding a Deriv market to Instruments.kt — the app can only offer a market its public
candles endpoint actually serves.

Usage:
    python3 tools/deriv_probe.py FLIP150 CBFLIP150 BOOM150N
"""
from __future__ import annotations

import asyncio
import json
import sys

import websockets

URLS = [
    "wss://api.derivws.com/trading/v1/options/ws/public",
    "wss://api.derivws.com/trading/v1/mt5/ws/public",
    "wss://ws.derivws.com/websockets/v3?app_id=1089",
]


async def ask(url: str, payload: dict, req_id: int = 1) -> dict:
    async with websockets.connect(url, open_timeout=20) as ws:
        await ws.send(json.dumps({**payload, "req_id": req_id}))
        while True:
            msg = json.loads(await asyncio.wait_for(ws.recv(), 25))
            if msg.get("req_id") != req_id:
                continue
            return msg


async def main() -> None:
    codes = sys.argv[1:] or ["CRASH150N", "FLIP150", "CBFLIP150"]
    for url in URLS:
        print(f"\n=== {url}")
        try:
            msg = await ask(url, {"active_symbols": "brief"})
        except Exception as e:  # noqa: BLE001
            print("  active_symbols failed:", type(e).__name__, e)
            continue
        if "error" in msg:
            print("  active_symbols error:", msg["error"].get("message"))
            continue
        syms = msg.get("active_symbols", [])
        print(f"  {len(syms)} symbols")
        for code in codes:
            hit = next((s for s in syms if code.upper() in json.dumps(s).upper()), None)
            print(f"  {code:12} in list: {'YES ' + (hit.get('display_name') or '') if hit else 'no'}")
        for code in codes:
            try:
                msg = await ask(url, {
                    "ticks_history": code, "adjust_start_time": 1, "count": 3,
                    "end": "latest", "style": "candles", "granularity": 180,
                })
            except Exception as e:  # noqa: BLE001
                print(f"  candles {code:12} -> {type(e).__name__}: {e}")
                continue
            if "error" in msg:
                print(f"  candles {code:12} -> error: {msg['error'].get('message')}")
            else:
                print(f"  candles {code:12} -> OK, {len(msg.get('candles', []))} candles: {msg.get('candles', [])[:1]}")


if __name__ == "__main__":
    asyncio.run(main())
