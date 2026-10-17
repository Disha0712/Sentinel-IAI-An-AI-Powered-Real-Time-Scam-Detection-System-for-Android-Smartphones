#!/usr/bin/env python3
"""
NeuroHawk — On-Device Latency Measurement Protocol
====================================================
Fixed protocol per user requirement (item 8):
  - Warm-up: 5 runs discarded
  - N >= 50 timed runs
  - Same device state: screen on, no charging assumed, BG services running
  - Same input text (fixed, representative)
  - Reports: p10, p25, p50, p75, p90, p95, max, mean

Method: ADB shell am broadcast triggers the InferenceBenchmarkReceiver
(to be added to the app), which runs inference N times and writes results
to /data/data/com.example.minorproject/files/latency_results.json.

This script pulls that file and reports the metrics.

Usage:
  1. Build and install debug APK:
       gradlew.bat assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
  2. Run this script:
       python ai_training/measure_latency.py [--n 50] [--device <serial>]

Output: ai_training/evaluation/phase2/latency_results_<timestamp>.json
"""
import subprocess
import json
import time
import sys
import argparse
import numpy as np
from pathlib import Path
from datetime import datetime

PACKAGE = "com.example.minorproject"
DEVICE_RESULTS_PATH = f"/data/data/{PACKAGE}/files/latency_results.json"
LOCAL_OUT = Path("ai_training/evaluation/phase2")
LOCAL_OUT.mkdir(parents=True, exist_ok=True)


def run_adb(args: list, check=True) -> str:
    cmd = ["adb"] + args
    try:
        result = subprocess.run(cmd, capture_output=True, text=True, timeout=30)
        if check and result.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args)} failed: {result.stderr.strip()}")
        return result.stdout.strip()
    except subprocess.TimeoutExpired:
        raise RuntimeError(f"adb command timed out: {' '.join(args)}")


def check_device(device: str = None) -> str:
    """Verify exactly one device is connected. Returns serial."""
    args = ["-s", device, "get-state"] if device else ["get-state"]
    try:
        state = run_adb(args)
        if state != "device":
            raise RuntimeError(f"Device not ready: state='{state}'")
        serial = device or run_adb(["get-serialno"])
        print(f"Device: {serial}")
        return serial
    except RuntimeError as e:
        print(f"ERROR: {e}")
        sys.exit(1)


def check_package_installed() -> bool:
    out = run_adb(["shell", "pm", "list", "packages", PACKAGE], check=False)
    return PACKAGE in out


def trigger_benchmark(n_runs: int, n_warmup: int) -> bool:
    """
    Trigger the InferenceBenchmarkReceiver via broadcast.
    Returns True if broadcast was accepted.
    """
    extra = f"--ei n_runs {n_runs} --ei n_warmup {n_warmup}"
    cmd = (
        f"am broadcast -a {PACKAGE}.BENCHMARK_INFERENCE {extra} "
        f"-n {PACKAGE}/.benchmark.InferenceBenchmarkReceiver"
    )
    result = run_adb(["shell", cmd], check=False)
    if "result=-1" in result or "Broadcast completed" in result:
        return True
    print(f"Broadcast response: {result}")
    # If receiver not found, we run ADB-shell based alternative
    return False


def pull_results() -> dict:
    """Pull the latency JSON from device."""
    local_tmp = LOCAL_OUT / "latency_raw.json"
    run_adb(["pull", DEVICE_RESULTS_PATH, str(local_tmp)])
    with open(local_tmp, encoding="utf-8") as f:
        return json.load(f)


def alternative_measure(n_runs: int, n_warmup: int) -> dict:
    """
    Alternative: measure inference by triggering scans via adb am start
    and reading logcat timestamps.

    This is a fallback when InferenceBenchmarkReceiver is not yet added to the APK.
    Returns a result dict with NOT_AVAILABLE for actual timings.
    """
    print("\nWARNING: InferenceBenchmarkReceiver not found in APK.")
    print("The dedicated benchmark receiver has not been added to the app yet.")
    print("On-device latency measurement: NOT_TESTED")
    print()
    print("Required next steps to enable this measurement:")
    print("  1. Add InferenceBenchmarkReceiver to app (Phase 6)")
    print("  2. Re-run this script after APK deployment")
    print()
    print("Known reference point (from DB records, NOT fixed-protocol measurement):")
    print("  p50 ≈ 390ms on Redmi Note 7 Pro (Android 10, API 29)")
    print("  Source: sentinel_db records from Phase 1 smoke test")
    print("  Method: NOT reliable (includes DB, overlay, coroutine overhead)")
    print("  Status: NOT_TESTED with fixed protocol")

    return {
        "status": "NOT_TESTED",
        "reason": "InferenceBenchmarkReceiver not yet added to APK. Add in Phase 6.",
        "reference": {
            "source": "DB records from Phase 1 smoke test (NOT fixed-protocol)",
            "p50_ms": 390,
            "note": "Includes DB write, overlay render, coroutine overhead. NOT pure inference.",
        },
        "protocol": {
            "n_runs_planned": n_runs,
            "n_warmup_planned": n_warmup,
            "input_text": "Fixed — see NEUROHAWK_LATENCY_PROTOCOL below",
        },
    }


NEUROHAWK_LATENCY_PROTOCOL = {
    "input_text": (
        "HDFC Bank: Your credit card statement for July is ready. "
        "Pay Rs 12,450 by Aug 15. Log in to https://hdfcbank.com"
    ),
    "rationale": "Fixed 120-char representative text: contains URL, amounts, bank name. "
                 "Same text used for every run to control for tokenizer variability.",
    "warmup_runs": 5,
    "timed_runs": 50,
    "device_state": "Screen ON, no charging, background services at default state, "
                    "same as normal use (not flight mode, not battery saver)",
    "metric_of_interest": "Pure TFLite inference time from start of tokenization "
                          "to end of softmax (NOT including DB write, overlay, or IPC)",
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--n", type=int, default=50, help="Number of timed runs")
    parser.add_argument("--warmup", type=int, default=5, help="Warmup runs to discard")
    parser.add_argument("--device", type=str, default=None, help="ADB device serial")
    args = parser.parse_args()

    print(f"NeuroHawk Latency Measurement Protocol")
    print(f"N={args.n} timed runs, {args.warmup} warmup runs")
    print()

    serial = check_device(args.device)

    if not check_package_installed():
        print(f"ERROR: {PACKAGE} not installed on device. Install APK first.")
        result = alternative_measure(args.n, args.warmup)
    else:
        print(f"Package {PACKAGE} found. Triggering benchmark...")
        triggered = trigger_benchmark(args.n, args.warmup)

        if triggered:
            print(f"Benchmark started. Waiting {args.n * 0.5:.0f}s for completion...")
            time.sleep(max(args.n * 0.5, 10))
            try:
                raw = pull_results()
                times = raw.get("inference_times_ms", [])
                if len(times) < args.n:
                    print(f"WARNING: Only {len(times)} results received, expected {args.n}")
                arr = np.array(times)
                result = {
                    "status": "MEASURED",
                    "device_serial": serial,
                    "n_timed_runs": len(arr),
                    "n_warmup_discarded": args.warmup,
                    "input_text": NEUROHAWK_LATENCY_PROTOCOL["input_text"][:80],
                    "p10_ms":  round(float(np.percentile(arr, 10)),  1),
                    "p25_ms":  round(float(np.percentile(arr, 25)),  1),
                    "p50_ms":  round(float(np.percentile(arr, 50)),  1),
                    "p75_ms":  round(float(np.percentile(arr, 75)),  1),
                    "p90_ms":  round(float(np.percentile(arr, 90)),  1),
                    "p95_ms":  round(float(np.percentile(arr, 95)),  1),
                    "max_ms":  round(float(np.max(arr)),             1),
                    "mean_ms": round(float(np.mean(arr)),            1),
                    "baseline_reference_p50_ms": 390,
                    "model": raw.get("model", "UNKNOWN"),
                    "device_state": raw.get("device_state", {}),
                }
                print(f"\nLatency results:")
                print(f"  p50: {result['p50_ms']} ms  |  p95: {result['p95_ms']} ms  |  mean: {result['mean_ms']} ms")
                print(f"  Baseline reference p50: {result['baseline_reference_p50_ms']} ms (DB-based, not fixed protocol)")
            except Exception as e:
                print(f"Could not pull results: {e}")
                result = alternative_measure(args.n, args.warmup)
        else:
            result = alternative_measure(args.n, args.warmup)

    result["protocol"] = NEUROHAWK_LATENCY_PROTOCOL
    result["measured_at"] = datetime.utcnow().isoformat() + "Z"

    ts = datetime.utcnow().strftime("%Y%m%d_%H%M%S")
    out_path = LOCAL_OUT / f"latency_results_{ts}.json"
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(result, f, indent=2, ensure_ascii=False)
    print(f"\nResults written to {out_path}")
    return result["status"] == "MEASURED"


if __name__ == "__main__":
    success = main()
    sys.exit(0 if success else 1)
