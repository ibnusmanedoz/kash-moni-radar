#!/usr/bin/env python3
"""Fetch candles from Deriv's public feed for the market-class backtest.

One websocket connection, paged requests (end = oldest open time received), so a symbol
gets as much history as Deriv keeps. Writes the edgescan CSV format:
    time,open,high,low,close,volume     (time = unix seconds, header row first)

Usage:
    python3 tools/deriv_fetch.py probe            # which symbols serve candles right now
    python3 tools/deriv_fetch.py fetch [GROUP]    # fetch (GROUP = synth | forex | metals | all)
"""
from __future__ import annotations

import asyncio
import json
import os
import sys
import time

import websockets

URL = "wss://api.derivws.com/trading/v1/options/ws/public"
OUT = os.environ.get("OUT_DIR", "/data/data/com.termux/files/home/KashMoniProjects/_logs/edgescan/data")

# 1h and 4h; 15m only where a strategy family needs an entry chart
TFS = [("60", 3600), ("240", 14400)]
M15 = [("15", 900)]
BIG_TFS = [("5", 300), ("30", 1800), ("1440", 86400)]
BIG_SYMBOLS = ["frxXAUUSD", "frxXAGUSD", "RB100", "RB200"]
M15_SYMBOLS = ["R_10", "R_25", "R_50", "R_75", "R_100", "1HZ100V", "BOOM1000", "CRASH1000",
               "RB100", "RB200", "JD100", "stpRNG",
               "frxEURUSD", "frxGBPUSD", "frxUSDJPY", "frxAUDUSD", "frxUSDCAD", "frxUSDCHF",
               "frxXAUUSD", "frxXAGUSD"]
ONLY = None   # set to a list of codes to refetch just those
PAGES = 10         # 2000 bars/request, paged back to Deriv's 1-year floor (~8 pages at 1h)

SYNTH = ["R_10", "R_25", "R_50", "R_75", "R_100",
         "1HZ10V", "1HZ25V", "1HZ50V", "1HZ75V", "1HZ100V",
         "BOOM500", "BOOM1000", "CRASH500", "CRASH1000",
         "stpRNG", "JD10", "JD100", "RB100", "RB200"]

FOREX = ["frxEURUSD", "frxGBPUSD", "frxUSDJPY", "frxAUDUSD", "frxUSDCAD",
         "frxUSDCHF", "frxEURJPY", "frxGBPJPY"]

METALS = ["frxXAUUSD", "frxXAGUSD"]


async def rpc(ws, payload, req_id):
    await ws.send(json.dumps({**payload, "req_id": req_id}))
    while True:
        msg = json.loads(await asyncio.wait_for(ws.recv(), 30))
        if msg.get("req_id") != req_id:
            continue
        return msg


async def probe():
    async with websockets.connect(URL, open_timeout=25) as ws:
        msg = await rpc(ws, {"active_symbols": "brief"}, 1)
        syms = {s["underlying_symbol"]: s for s in msg.get("active_symbols", [])}
        print(f"active_symbols: {len(syms)}")
        for group, codes in (("synth", SYNTH), ("forex", FOREX), ("metals", METALS)):
            print(f"\n=== {group}")
            for code in codes:
                s = syms.get(code)
                if not s:
                    print(f"  {code:10s} NOT in active_symbols")
                    continue
                msg = await rpc(ws, {"ticks_history": code, "adjust_start_time": 1, "count": 5, "granularity": 14400,
                                     "style": "candles", "end": "latest"}, int(time.time() * 1000) % 100000)
                candles = (msg.get("candles") or [])
                nm = s.get("underlying_symbol_name", "")
                if not candles:
                    print(f"  {code:10s} {nm[:28]:30s} no candles ({msg.get('error', {}).get('message', '')})")
                else:
                    print(f"  {code:10s} {nm[:28]:30s} ok, last bar {candles[-1]['epoch']}")


async def candles(ws, code, gran, pages, req_base):
    got: dict[int, list] = {}
    end = "latest"
    stale = 0
    for p in range(pages):
        cs = []
        for attempt in range(6):
            msg = await rpc(ws, {"ticks_history": code, "adjust_start_time": 1, "count": 2000, "granularity": gran,
                                 "style": "candles", "end": end}, req_base + p + attempt)
            cs = msg.get("candles") or []
            err = (msg.get("error") or {}).get("message", "")
            if cs or "rate limit" not in err.lower():
                break
            await asyncio.sleep(2.0 + attempt * 2.0)
        if not cs:
            if p == 0:
                print(f"    {code} {gran}s: no candles ({msg.get('error', {}).get('message', '')})")
            break
        before = len(got)
        for c in cs:
            got[int(c["epoch"])] = c
        # Deriv clamps history to a rolling ~1-year floor: a page that adds nothing new means stop.
        new = len(got) - before
        end = int(cs[0]["epoch"]) - 1
        await asyncio.sleep(0.2)
        # a page that adds nothing new twice in a row means we are past Deriv's history floor
        stale = stale + 1 if new == 0 else 0
        if stale >= 2:
            break
    return sorted(got.values(), key=lambda c: int(c["epoch"]))


async def fetch_group(group: str, codes=None, tfs=None):
    codes = codes if codes is not None else {"synth": SYNTH, "forex": FOREX, "metals": METALS, "all": SYNTH + FOREX + METALS}[group]
    tfs = tfs or TFS
    os.makedirs(OUT, exist_ok=True)
    async with websockets.connect(URL, open_timeout=25) as ws:
        base = int(time.time() * 1000) % 100000
        for n, code in enumerate(codes):
            for tag, gran in tfs:
                rows = await candles(ws, code, gran, PAGES, base + n * 100)
                if len(rows) < 400:
                    print(f"  {code} {tag}m: only {len(rows)} bars - skipped")
                    continue
                path = os.path.join(OUT, f"{code}_{tag}.csv")
                with open(path, "w") as f:
                    f.write("time,open,high,low,close,volume\n")
                    for c in rows:
                        f.write(f"{int(c['epoch'])},{c['open']},{c['high']},{c['low']},{c['close']},{c.get('volume', 0)}\n")
                days = (int(rows[-1]["epoch"]) - int(rows[0]["epoch"])) / 86400
                print(f"  {code} {tag}m: {len(rows)} bars, {days:.0f} days, {rows[0]['epoch']} -> {rows[-1]['epoch']}")
                await asyncio.sleep(0.2)


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "probe"
    if mode == "probe":
        asyncio.run(probe())
    elif mode == "big":
        PAGES = 40          # 5m: 80k bars ~ 139 days; 30m/1d need far less
        asyncio.run(fetch_group("big", BIG_SYMBOLS, BIG_TFS))
    elif mode == "m15":
        PAGES = 14          # 2000 bars/request -> ~250 days of 15m
        asyncio.run(fetch_group("m15", M15_SYMBOLS, M15))
    else:
        asyncio.run(fetch_group(sys.argv[2] if len(sys.argv) > 2 else "all"))
