"""Prints a Markdown table of line coverage per package from JaCoCo's CSV (for the CI summary)."""
import csv
import sys
from collections import defaultdict

DOMAIN = ("accounts", "wallet", "catalog", "fees", "fraud", "funds", "payment", "billpay", "billers",
          "reconciliation")

path = sys.argv[1]
import os
if not os.path.exists(path):
    print("Coverage report not produced (an earlier step failed).")
    sys.exit(0)
covered, missed = defaultdict(int), defaultdict(int)
with open(path, newline="", encoding="utf-8") as f:
    for row in csv.DictReader(f):
        if "Controller" in row["CLASS"] or "Config" in row["CLASS"]:
            continue
        pkg = row["PACKAGE"].replace("com.paylink.paylink_api", "").strip(".") or "(root)"
        covered[pkg] += int(row["LINE_COVERED"])
        missed[pkg] += int(row["LINE_MISSED"])

print("### Line coverage (domain logic, controllers and config excluded)\n")
print("| Package | Covered | Missed | Line coverage |\n|---|---:|---:|---:|")
tc = tm = 0
for pkg in sorted(covered):
    c, m = covered[pkg], missed[pkg]
    if pkg.split(".")[0] in DOMAIN:
        tc, tm = tc + c, tm + m
    print(f"| {pkg} | {c} | {m} | {100 * c / max(c + m, 1):.1f}% |")
print(f"| **Domain total** | {tc} | {tm} | **{100 * tc / max(tc + tm, 1):.1f}%** |")
