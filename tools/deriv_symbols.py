#!/usr/bin/env python3
"""List Deriv's live symbols (its public `active_symbols` list) and print the ones that match a filter.

Used to check the exact API code + digits of a Deriv market before adding it to
`core/.../market/Instruments.kt` (the app maps its own MT5-style symbol to the Deriv code).

Usage:
    python3 tools/deriv_symbols.py                # crash/boom/flip/volatility/step/range
    python3 tools/deriv_symbols.py FLIP           # only symbols whose code or name contains FLIP
"""
from __future__ import annotations

import asyncio
import json
import sys

import websockets

URL = "wss://api.derivws.com/trading/v1/options/ws/public"
DEFAULT_KEYS = ("FLIP", "CRASH", "BOOM", "VOL", "STEP", "RANGE", "JUMP", "BULL", "BEAR")


async def fetch() -> list[dict]:
    async with websockets.connect(URL, open_timeout=25) as ws:
        await ws.send(json.dumps({"active_symbols": "brief", "req_id": 1}))
        while True:
            msg = json.loads(await asyncio.wait_for(ws.recv(), 30))
            if msg.get("req_id") != 1:
                continue
            if "error" in msg:
                raise SystemExit(f"Deriv error: {msg['error']}")
            return msg.get("active_symbols", [])


def main() -> None:
    keys = tuple(k.upper() for k in sys.argv[1:]) or DEFAULT_KEYS
    rows = []
    for s in asyncio.run(fetch()):
        code = s.get("underlying_symbol") or s.get("symbol") or ""
        name = s.get("display_name") or s.get("underlying_symbol_name") or ""
        if any(k in code.upper() or k in name.upper() for k in keys):
            rows.append((code, name, s.get("market"), s.get("submarket"), s.get("pip"), s.get("exchange_is_open")))
    print(f"{len(rows)} match(es)")
    for code, name, market, submarket, pip, is_open in sorted(rows):
        print(f"{code:16} | {name:40} | {market}/{submarket} | pip={pip} | open={is_open}")


if __name__ == "__main__":
    main()
