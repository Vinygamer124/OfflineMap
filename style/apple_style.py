#!/usr/bin/env python3
"""Đổi màu style CoMaps sang bảng màu gần Apple Maps (theo tên biến trong colors.mapcss)."""
import glob, re, sys

# (regex tên biến, màu sáng, màu tối). Luật khớp đầu tiên thắng.
RULES = [
    (r"background|^land$",            "#F5F4EF", "#1C1C1E"),
    (r"^water(?!.*(label|text))",     "#9BD3F5", "#17334F"),
    (r"^(park|garden|grass|green|meadow)(?!.*(label|text))", "#C5EBB0", "#1E3A27"),
    (r"^(forest|wood)(?!.*(label|text))", "#B4E0A0", "#1A3322"),
    (r"^(sand|beach)",                "#F7ECC6", "#3A3424"),
    (r"^building(?!.*(border|outline|label|text))", "#E9E6E0", "#2C2C2F"),
    (r"^(motorway|trunk)(?!.*(casing|label|text|shield))", "#FFD36B", "#8A6A2F"),
    (r"^primary(?!.*(casing|label|text|shield))", "#FFE391", "#6E5C33"),
    (r"^(secondary|tertiary|residential|street|road)(?!.*(casing|label|text|shield))", "#FFFFFF", "#48484C"),
    (r"casing",                       "#D9D6CF", "#111113"),
]
VAR = re.compile(r"^(\s*@([\w-]+)\s*:\s*)(#[0-9A-Fa-f]{3,8})(\s*;.*)$")

def patch(path, dark):
    out, hits, names = [], [], []
    for line in open(path, encoding="utf-8").read().split("\n"):
        m = VAR.match(line)
        if m:
            names.append(m[2])
            for rx, light, night in RULES:
                if re.search(rx, m[2], re.I):
                    line = m[1] + (night if dark else light) + m[4]
                    hits.append(m[2])
                    break
        out.append(line)
    open(path, "w", encoding="utf-8").write("\n".join(out))
    print(f"{path}: đổi {len(hits)}/{len(names)} màu: {', '.join(hits)}")
    print(f"  không đổi: {', '.join(n for n in names if n not in hits)}")
    return len(hits)

core = sys.argv[1]
files = glob.glob(f"{core}/data/styles/*/*/colors.mapcss")
if not files or sum(patch(f, re.search(r"dark|night", f[len(core):]) is not None) for f in files) == 0:
    sys.exit("Không đổi được màu nào: kiểm tra lại đường dẫn / tên biến của CoMaps")
