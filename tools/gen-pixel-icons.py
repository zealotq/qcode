#!/usr/bin/env python3
"""QCode 应用内 28 个图标：gen-skins.py 的图元 → PIL 光栅化 → 16×16 网格像素图标 → PixelIcons.kt。

向 omarchy 靠拢（2026-12-12 教授「全做，全面qcode化」）：omarchy 官方品牌就是矩形网格平涂
像素字（logo 15×15 单 path、wordmark 211 个 rect、单一填色），启动器图标已经像素化
（tools/make-pixel-icon.py）。这里把应用内 28 个图标（dock/标签页/设置分区/浏览器工具条）
折进同一套语言：16×16 网格、平涂、无抗锯齿。Eink 皮肤吃它们（SketchImage → pixelVector，
图标自带 omarchy 色板，不再吃 tint）；其余本地皮肤继续用 OmarchyIcons 的平滑矢量。

管线：exec 素材/scripts/gen-skins.py 拿 ICONS/ORDER/THEMES（omarchy 色板）→ 解析每个图标的
SVG 片段（图元只有 path M/L/Q/Z + rect/circle/ellipse，实测无相对命令、无负坐标）→ PIL
ImageDraw 光栅化（S=8 超采样，32→256）→ 16×16 box 降采样 + 每格覆盖率阈值 + 主导色 →
每色合并水平游程成矩形 → PixelIcons.kt。

{bg} 填充（set-general 的旋钮心）不画——暗底同色，画了也看不见。

用法：python3 tools/gen-pixel-icons.py [--sheet]
  --sheet  额外把 28 个图标的 16×16 ASCII 接触表打到 stdout，验收用。
"""
import os
import re
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SKINS_PY = os.path.join(ROOT, "素材", "scripts", "gen-skins.py")
OUT_KT = os.path.join(ROOT, "android", "app", "src", "main", "java", "com", "qcode", "zcode", "ui", "icons", "PixelIcons.kt")

S = 8                 # 超采样倍率：32 视口 → 256 画布
GRID = 16             # 输出网格 16×16
THRESHOLD = 0.35      # 每格覆盖率阈值：低于它的半格收掉，块面才干净
VIEW = 32             # 图元坐标视口

# omarchy 色板（gen-skins.py THEMES['omarchy']）。键 = 图元里的 {占位}。
PALETTE = {
    "accent": (0xF9, 0xE2, 0xAF),
    "blue": (0x89, 0xB4, 0xFA),
    "green": (0xA6, 0xE3, 0xA1),
    "purple": (0xCB, 0xA6, 0xF7),
    "red": (0xF3, 0x8B, 0xA8),
    "text": (0xCD, 0xD6, 0xF4),
    "bg": (0x1E, 0x1E, 0x2E),   # 只用于识别「跳过 bg 填充」
}
KEY_ORDER = ["accent", "blue", "green", "purple", "red", "text"]  # 主导色平票时的优先序


# ---------------------------------------------------------------- SVG 片段解析

def parse_fragment(frag: str) -> list[dict]:
    """把图标的 SVG 片段拆成图元列表（path/rect/circle/ellipse），占位符换成色值。"""
    prims = []
    for m in re.finditer(r"<(path|rect|circle|ellipse)\b([^>]*?)/>", frag):
        tag, attrs = m.group(1), m.group(2)
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', attrs))
        for k, v in list(a.items()):
            for key, rgb in PALETTE.items():
                v = v.replace("{" + key + "}", "#%02x%02x%02x" % rgb)
            a[k] = v
        a["_tag"] = tag
        prims.append(a)
    return prims


def color_of(v: str | None) -> tuple | None:
    """'#f9e2af' / 'none' / None → (r,g,b) 或 None。"""
    if not v or v == "none":
        return None
    v = v.lstrip("#")
    return (int(v[0:2], 16), int(v[2:4], 16), int(v[4:6], 16))


def flatten_path(d: str) -> list[list[tuple]]:
    """M/L/Q/Z（全绝对）→ 子路径点列（Q 按 12 段折线展开）。"""
    subs: list[list[tuple]] = []
    cur: list[tuple] = []
    pos = (0.0, 0.0)
    start = (0.0, 0.0)
    for cmd, args in re.findall(r"([MLQZ])([^MLQZ]*)", d):
        nums = [float(x) for x in re.findall(r"-?\d+(?:\.\d+)?", args)]
        if cmd == "M":
            if cur:
                subs.append(cur)
            cur = [(nums[0], nums[1])]
            pos = start = (nums[0], nums[1])
        elif cmd == "L":
            for i in range(0, len(nums), 2):
                pos = (nums[i], nums[i + 1])
                cur.append(pos)
        elif cmd == "Q":
            for i in range(0, len(nums), 4):
                p1 = (nums[i], nums[i + 1])
                p2 = (nums[i + 2], nums[i + 3])
                for t in [j / 12 for j in range(1, 13)]:
                    u = 1 - t
                    cur.append((u * u * pos[0] + 2 * u * t * p1[0] + t * t * p2[0],
                                u * u * pos[1] + 2 * u * t * p1[1] + t * t * p2[1]))
                pos = p2
        elif cmd == "Z":
            cur.append(start)
            pos = start
    if cur:
        subs.append(cur)
    return subs


# ---------------------------------------------------------------- PIL 光栅化

def draw_prim(dr: ImageDraw.ImageDraw, p: dict) -> None:
    tag = p["_tag"]
    if tag == "path":
        stroke = color_of(p.get("stroke"))
        fill = color_of(p.get("fill"))
        sw = float(p.get("stroke-width", "1.6")) * S
        for sub in flatten_path(p["d"]):
            pts = [(x * S, y * S) for x, y in sub]
            if fill is not None and len(pts) >= 3:
                dr.polygon(pts, fill=fill)
            if stroke is not None:
                r = sw / 2
                for x, y in pts:  # 圆头端点
                    dr.ellipse([x - r, y - r, x + r, y + r], fill=stroke)
                if len(pts) >= 2:
                    dr.line(pts, fill=stroke, width=max(1, round(sw)), joint="curve")
    elif tag == "rect":
        x, y = float(p["x"]) * S, float(p["y"]) * S
        w, h = float(p["width"]) * S, float(p["height"]) * S
        rx = float(p.get("rx", "0")) * S
        stroke = color_of(p.get("stroke"))
        fill = color_of(p.get("fill"))
        if fill is not None and fill != PALETTE["bg"]:
            dr.rounded_rectangle([x, y, x + w, y + h], radius=rx, fill=fill)
        if stroke is not None:
            dr.rounded_rectangle([x, y, x + w, y + h], radius=rx, outline=stroke, width=max(1, round(float(p.get("stroke-width", "1.6")) * S)))
    elif tag in ("circle", "ellipse"):
        cx, cy = float(p["cx"]) * S, float(p["cy"]) * S
        rx = float(p.get("r", p.get("rx"))) * S
        ry = float(p.get("ry", p.get("r", rx))) * S
        stroke = color_of(p.get("stroke"))
        fill = color_of(p.get("fill"))
        box = [cx - rx, cy - ry, cx + rx, cy + ry]
        if fill is not None and fill != PALETTE["bg"]:
            dr.ellipse(box, fill=fill)
        if stroke is not None:
            dr.ellipse(box, outline=stroke, width=max(1, round(float(p.get("stroke-width", "1.6")) * S)))


def rasterize(frag: str) -> Image.Image:
    img = Image.new("RGBA", (VIEW * S, VIEW * S), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    for p in parse_fragment(frag):
        draw_prim(dr, p)
    return img


# ---------------------------------------------------------------- 降采样 + 量化

def quantize(img: Image.Image) -> list[list[str | None]]:
    """256 → 16×16：每格按色板计覆盖率，总覆盖 ≥ 阈值才亮，颜色取主导色键。"""
    cell = (VIEW * S) // GRID
    grid: list[list[str | None]] = []
    for gy in range(GRID):
        row: list[str | None] = []
        for gx in range(GRID):
            counts = {k: 0.0 for k in KEY_ORDER}
            total = 0.0
            for py in range(gy * cell, (gy + 1) * cell):
                for px in range(gx * cell, (gx + 1) * cell):
                    r, g, b, a = img.getpixel((px, py))
                    if a == 0:
                        continue
                    w = a / 255
                    total += w
                    for k in KEY_ORDER:
                        rgb = PALETTE[k]
                        if (r, g, b) == rgb:
                            counts[k] += w
                            break
            if total / (cell * cell) < THRESHOLD:
                row.append(None)
            else:
                row.append(max(counts, key=lambda k: counts[k]) if max(counts.values()) > 0 else None)
        grid.append(row)
    return grid


def runs_path(grid: list[list[str | None]], key: str) -> str:
    """一个色键的亮格 → 水平游程合并的矩形 path。"""
    segs = []
    for y, row in enumerate(grid):
        x = 0
        while x < GRID:
            if row[x] == key:
                x0 = x
                while x < GRID and row[x] == key:
                    x += 1
                segs.append(f"M{x0} {y}h{x - x0}v1h{x0 - x}Z")
            else:
                x += 1
    return " ".join(segs)


# ---------------------------------------------------------------- Kotlin 输出

def camel(icon_id: str) -> str:
    return "".join(w.capitalize() for w in icon_id.split("-"))


def main() -> None:
    ns: dict = {}
    exec(open(SKINS_PY, encoding="utf-8").read(), ns)
    icons, order, labels = ns["ICONS"], ns["ORDER"], ns.get("LABELS", {})
    sheet = "--sheet" in sys.argv

    entries = []
    for icon_id in order:
        grid = quantize(rasterize(icons[icon_id]))
        keys = [k for k in KEY_ORDER if any(c == k for row in grid for c in row)]
        paths = [(k, runs_path(grid, k)) for k in keys]
        lit = sum(1 for row in grid for c in row if c)
        entries.append((icon_id, paths, lit))
        if sheet:
            print(f"--- {icon_id} ({labels.get(icon_id, '')}) 亮格 {lit} ---")
            for row in grid:
                print("".join("#" if c else "." for c in row))

    lines = [
        "package com.qcode.zcode.ui.icons",
        "",
        "// 由 tools/gen-pixel-icons.py 从 素材/scripts/gen-skins.py 的 ICONS 图元生成（omarchy 色板），不要手改。",
        "// 16×16 网格像素图标：向 omarchy 官方品牌的矩形网格平涂像素字靠拢（启动器图标同一套语言，",
        "// tools/make-pixel-icon.py）。Eink 与 Terminal 皮肤经 SketchImage.pixelVector 消费——图标自带色板，不吃 tint。",
        "",
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.graphics.SolidColor",
        "import androidx.compose.ui.graphics.vector.ImageVector",
        "import androidx.compose.ui.graphics.vector.addPathNodes",
        "import androidx.compose.ui.unit.dp",
        "",
        "object PixelIcons {",
        "",
    ]
    for icon_id, paths, _ in entries:
        label = labels.get(icon_id, "")
        lines.append(f"    /** {icon_id}{' — ' + label if label else ''} */")
        lines.append(f"    val {camel(icon_id)}: ImageVector by lazy {{ build(\"pixel-{icon_id}\", listOf(")
        for k, d in paths:
            # 8 位 ARGB（FF alpha 前缀）——Color(Long) 吃 0xAARRGGBB，6 位会成 alpha=0 全透明。
            lines.append(f"        0xFF{PALETTE[k][0]:02X}{PALETTE[k][1]:02X}{PALETTE[k][2]:02X} to \"{d}\",")
        lines.append("    )) }")
        lines.append("")
    lines += [
        "    private fun build(name: String, paths: List<Pair<Long, String>>): ImageVector =",
        "        ImageVector.Builder(name = name, defaultWidth = 16.dp, defaultHeight = 16.dp, viewportWidth = 16f, viewportHeight = 16f).apply {",
        "            // Color(Long) 而非 Color(ULong)：ULong 是宽色域打包构造器，会把高 32 位当 colorSpace ID 解析，",
        "            // 裸 0xAARRGGBB.toULong() 解出非法 ID 46 → drawPath 填色崩（eink 像素图标崩溃循环，2026-12-12）。",
        "            for ((argb, d) in paths) addPath(pathData = addPathNodes(d), fill = SolidColor(Color(argb)))",
        "        }.build()",
        "}",
        "",
    ]
    with open(OUT_KT, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print(f"\n写出 {OUT_KT}（{len(entries)} 个图标）")


if __name__ == "__main__":
    main()