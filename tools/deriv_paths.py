#!/usr/bin/env python3
"""Try every plausible Deriv WebSocket path, to see which ones accept `active_symbols`.

Radar's feed uses the options/public endpoint. This script exists to re-check, when a market the
user sees in MT5 (but that isn't on the public list) might be reachable some other way.
"""
from __future__ import annotations

import asyncio
import json

import websockets

PATHS = [
    "wss://api.derivws.com/trading/v1/options/ws/public",
    "wss://api.derivws.com/trading/v1/mt5/ws/public",
    "wss://api.derivws.com/trading/v1/mt5/ws",
    "wss://api.derivws.com/trading/v1/ws/public",
    "wss://api.derivws.com/trading/v1/options/ws",
    "wss://ws.derivws.com/websockets/v3?app_id=1089",
    "wss://ws.binaryws.com/websockets/v3?app_id=1089",
]


async def probe(url: str) -> None:
    try:
        async with websockets.connect(url, open_timeout=15) as ws:
            await ws.send(json.dumps({"active_symbols": "brief", "req_id": 1}))
            msg = json.loads(await asyncio.wait_for(ws.recv(), 20))
            n = len(msg.get("active_symbols", []))
            has_flip = "flip" in json.dumps(msg).lower()
            print(f"OK   {url:60} symbols={n} flip={has_flip}")
    except Exception as e:  # noqa: BLE001
        print(f"FAIL {url:60} {type(e).__name__}: {e}")


async def main() -> None:
    for p in PATHS:
        await probe(p)


if __name__ == "__main__":
    asyncio.run(main())
