#!/usr/bin/env python3
"""QCode 启动器图标：figlet Slant Q + 光标 → 24×11 网格像素化 → 5 档自适应图标前景。

向 omarchy 靠拢（2026-12-12 教授指令「把图标像素化，向omarchy靠拢，字体用明亮的黄色」）：
omarchy 官方品牌就是矩形网格平涂像素字（logo 15×15 单 path、wordmark 211 个 rect、单一填色），
这里把 figlet Q 折进同一套语言——网格方块、单色平涂、无抗锯齿毛边。字形取明亮的黄 #FFD646
（catppuccin 黄 #F9E2AF 偏奶油，#FFD646 在暗底 #1E1E2E 上对比 ~11.7:1）。

管线：源 PNG（素材/out/qcode-icon-figlet-source.png，be388af 的 figlet 版前景）→ 裁内容
bbox → BOX 降采样到 24×11（cell≈8px@324，方格）→ alpha>110 阈值成格 → 每档画布按源 bbox
的相对位置重画矩形格（累计取整，格与格无缝）→ mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground.png。

只动启动器前景；通知小图标 ic_stat_qcode.xml（白色剪影，Android 单色规范）和自适应图标的
背景层 @color/icon_bg（#1E1E2E）都不动。monochrome 层复用前景，跟着一起变像素黄。

用法：python3 tools/make-pixel-icon.py [源png] [res目录]
默认：素材/out/qcode-icon-figlet-source.png + android/app/src/main/res
"""
import os
import sys

from PIL import Image

# 网格：源 196×90（324 画布里的内容 bbox）÷ cell 8 ≈ 24×11 方格。
GRID_W, GRID_H = 24, 11
ALPHA_THRESHOLD = 110          # BOX 降采样后的覆盖率阈值（~0.43）：边缘半格收掉，块面才干净。
GLYPH = (0xFF, 0xD6, 0x46)     # 明亮的黄 #FFD646。

SIZES = [(108, "mdpi"), (162, "hdpi"), (216, "xhdpi"), (324, "xxhdpi"), (432, "xxxhdpi")]


def glyph_grid(src: Image.Image) -> list[list[bool]]:
    """裁内容 bbox → BOX 降采样到 GRID_W×GRID_H → 阈值成 0/1 格。"""
    crop = src.crop(src.getbbox())
    small = crop.resize((GRID_W, GRID_H), Image.BOX)
    return [[small.getpixel((x, y))[3] > ALPHA_THRESHOLD for x in range(GRID_W)] for y in range(GRID_H)]


def render(canvas: int, grid: list[list[bool]], src_bbox: tuple, src_size: int) -> Image.Image:
    """一档画布：内容框按源 bbox 的相对位置摆放，每格一个矩形（累计取整，无缝无重叠）。"""
    img = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    px = img.load()
    x0 = src_bbox[0] / src_size * canvas
    y0 = src_bbox[1] / src_size * canvas
    cw = (src_bbox[2] - src_bbox[0]) / src_size * canvas / GRID_W
    ch = (src_bbox[3] - src_bbox[1]) / src_size * canvas / GRID_H
    for gy in range(GRID_H):
        for gx in range(GRID_W):
            if not grid[gy][gx]:
                continue
            left = round(x0 + gx * cw)
            right = round(x0 + (gx + 1) * cw)
            top = round(y0 + gy * ch)
            bottom = round(y0 + (gy + 1) * ch)
            for py in range(top, bottom):
                for pxx in range(left, right):
                    px[pxx, py] = (*GLYPH, 255)
    return img


def main() -> None:
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    src_path = sys.argv[1] if len(sys.argv) > 1 else os.path.join(root, "素材", "out", "qcode-icon-figlet-source.png")
    res_dir = sys.argv[2] if len(sys.argv) > 2 else os.path.join(root, "android", "app", "src", "main", "res")
    src = Image.open(src_path).convert("RGBA")
    bbox = src.getbbox()
    grid = glyph_grid(src)
    lit = sum(sum(row) for row in grid)
    print(f"源 {src_path}：{src.size}，内容 bbox {bbox}，网格 {GRID_W}×{GRID_H}，亮格 {lit}/{GRID_W*GRID_H}")
    for size, density in SIZES:
        img = render(size, grid, bbox, src.size[0])
        out = os.path.join(res_dir, f"mipmap-{density}", "ic_launcher_foreground.png")
        os.makedirs(os.path.dirname(out), exist_ok=True)
        img.save(out)
        print(f"  {density}: {out} ({os.path.getsize(out)} B)")


if __name__ == "__main__":
    main()