#!/usr/bin/env python3
"""Assemble la page embarquée dans l'APK : template + polices en base64."""
import base64
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
tpl = (ROOT / "tools" / "cadran.html.template").read_text(encoding="utf-8")

m = re.search(r"<script>(.*)</script>", tpl, re.S)
if not m:
    sys.exit("script inline introuvable")
tmp = ROOT / "tools" / "_check.js"
tmp.write_text(m.group(1), encoding="utf-8")
r = subprocess.run(["node", "--check", str(tmp)], capture_output=True, text=True)
tmp.unlink()
if r.returncode != 0:
    sys.exit("node --check KO:\n" + r.stderr)

out = tpl
for key, name in (("__INSTR__", "instrument-serif-400.woff2"), ("__JOST__", "jost-var.woff2")):
    out = out.replace(key, base64.b64encode((ROOT / "fonts" / name).read_bytes()).decode())

dest = ROOT / "app" / "src" / "main" / "assets" / "cadran.html"
dest.parent.mkdir(parents=True, exist_ok=True)
dest.write_text(out, encoding="utf-8")
print(f"OK {dest} ({len(out)} octets)")
