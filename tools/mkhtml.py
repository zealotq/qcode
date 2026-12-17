#!/usr/bin/env python3
"""README.md → README.html（GitHub 风预览，图片相对路径原样保留）。"""
import markdown, sys, pathlib, re

def gh_slug(value, separator):
    r"""GitHub 锚点同款：小写、只留 \w/空格/横线（CJK 保留）、每个空格一个横线（不合并——
    「Lineage & acknowledgments」去掉 & 后是双空格，GitHub 给 lineage--acknowledgments）。"""
    value = re.sub(r"[^\w\s-]", "", value.strip().lower())
    return re.sub(r"\s", separator, value)

src = pathlib.Path(sys.argv[1])
dst = pathlib.Path(sys.argv[2])
text = src.read_text(encoding="utf-8")
body = markdown.markdown(text, extensions=["tables", "fenced_code", "attr_list", "sane_lists", "md_in_html", "toc"], extension_configs={"toc": {"slugify": gh_slug}})

css = """
:root { color-scheme: light dark; }
* { box-sizing: border-box; }
body { margin: 0; padding: 24px 16px 80px; background: #ffffff; color: #1f2328;
  font: 16px/1.6 -apple-system, "Segoe UI", "Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", Helvetica, Arial, sans-serif; }
main { max-width: 980px; margin: 0 auto; }
h1, h2, h3 { font-weight: 600; line-height: 1.25; margin-top: 24px; margin-bottom: 16px; }
h1 { font-size: 2em; padding-bottom: .3em; border-bottom: 1px solid #d8dee4; }
h2 { font-size: 1.5em; padding-bottom: .3em; border-bottom: 1px solid #d8dee4; }
h3 { font-size: 1.25em; }
p { margin-top: 0; margin-bottom: 16px; }
a { color: #0969da; text-decoration: none; }
a:hover { text-decoration: underline; }
div[align="center"] { text-align: center; }
img { max-width: 100%; }
table { border-collapse: collapse; max-width: 100%; margin-bottom: 16px; }
table img { display: block; }
td, th { border: 1px solid #d8dee4; padding: 6px 13px; }
th { background: #f6f8fa; font-weight: 600; }
tr { background: #ffffff; }
tr:nth-child(2n) { background: #f6f8fa; }
code { font: .85em/1.45 ui-monospace, "SFMono-Regular", "Cascadia Code", Menlo, Consolas, monospace;
  background: #f0f1f2; padding: .2em .4em; border-radius: 6px; }
pre { background: #f6f8fa; padding: 16px; border-radius: 6px; overflow: auto; line-height: 1.45; }
pre code { background: transparent; padding: 0; font-size: 85%; }
blockquote { margin: 0 0 16px; padding: 0 1em; color: #59636e; border-left: .25em solid #d8dee4; }
hr { height: 1px; border: 0; background: #d8dee4; margin: 24px 0; }
ul, ol { margin-top: 0; padding-left: 2em; }
li { margin-bottom: .25em; }
details { margin-bottom: 16px; }
summary { cursor: pointer; }
strong { font-weight: 600; }
@media (prefers-color-scheme: dark) {
  body { background: #0d1117; color: #e6edf3; }
  h1, h2 { border-bottom-color: #3d444d; }
  a { color: #4493f8; }
  td, th { border-color: #3d444d; }
  th { background: #151b23; }
  tr { background: #0d1117; }
  tr:nth-child(2n) { background: #151b23; }
  code { background: #262c36; }
  pre { background: #151b23; }
  blockquote { color: #9198a1; border-left-color: #3d444d; }
  hr { background: #3d444d; }
}
"""

html = f"""<!DOCTYPE html>
<html lang="zh">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>QCode</title>
<style>{css}</style>
</head>
<body>
<main>
{body}
</main>
</body>
</html>
"""
# 预览互链：HTML 版里指向对方的 .html（.md 互链在浏览器里是源码文本）。
html = html.replace('href="README.en.md"', 'href="README.en.html"').replace('href="README.md"', 'href="README.html"')
dst.write_text(html, encoding="utf-8")
print(f"{dst} written ({dst.stat().st_size} bytes)")