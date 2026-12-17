#!/usr/bin/env python3
"""生成 5 套皮肤 × 28 个图标的 SVG。每个图标用主题色板换色。"""
import os

# 5 套主题的色板
THEMES = {
    'omarchy': {  # 主题一 Catppuccin Mocha
        'bg': '#1e1e2e', 'accent': '#f9e2af', 'blue': '#89b4fa',
        'green': '#a6e3a1', 'purple': '#cba6f7', 'red': '#f38ba8',
        'text': '#cdd6f4', 'radius': 12,
    },
    'tokyo': {  # 主题二 Tokyo Night
        'bg': '#1a1b26', 'accent': '#7aa2f7', 'blue': '#bb9af7',
        'green': '#9ece6a', 'purple': '#bb9af7', 'red': '#f7768e',
        'text': '#c0caf5', 'radius': 12,
    },
    'gruvbox': {  # 主题三 Gruvbox
        'bg': '#282828', 'accent': '#fe8019', 'blue': '#83a598',
        'green': '#b8bb26', 'purple': '#d3869b', 'red': '#fb4934',
        'text': '#ebdbb2', 'radius': 12,
    },
    'qwatermark': {  # 主题四 Q 水印（同 omarchy 色板）
        'bg': '#1e1e2e', 'accent': '#f9e2af', 'blue': '#89b4fa',
        'green': '#a6e3a1', 'purple': '#cba6f7', 'red': '#f38ba8',
        'text': '#cdd6f4', 'radius': 12,
    },
    'terminal': {  # 主题五 终端风
        'bg': '#11111b', 'accent': '#f9e2af', 'blue': '#89b4fa',
        'green': '#a6e3a1', 'purple': '#cba6f7', 'red': '#f38ba8',
        'text': '#cdd6f4', 'radius': 6,
    },
}

# 28 个图标的 SVG path（用 {accent} {blue} {green} {purple} {red} {text} 占位）
ICONS = {
    # ---- dock 6 ----
    'dock-new-task': '<path d="M6 8 Q6 5 9 5 L23 5 Q26 5 26 8 L26 18 Q26 21 23 21 L12 21 L7 25 L7 21 Q6 21 6 18 Z" stroke="{accent}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M16 10 L16 17 M12.5 13.5 L19.5 13.5" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/>',
    'dock-workflow': '<rect x="5" y="5" width="8" height="6" rx="1.5" stroke="{blue}" stroke-width="1.6" fill="none"/><rect x="19" y="13" width="8" height="6" rx="1.5" stroke="{blue}" stroke-width="1.6" fill="none"/><rect x="5" y="21" width="8" height="6" rx="1.5" stroke="{blue}" stroke-width="1.6" fill="none"/><path d="M13 8 L19 14 M19 18 L13 23" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/>',
    'dock-market': '<path d="M6 12 L8 6 L24 6 L26 12" stroke="{accent}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M6 12 Q6 15 9 15 Q12 15 12 12 Q12 15 16 15 Q19 15 19 12 Q19 15 23 15 Q26 15 26 12" stroke="{accent}" stroke-width="1.6" stroke-linecap="round" fill="none"/><path d="M7 15 L7 26 L25 26 L25 15" stroke="{accent}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><rect x="13" y="19" width="6" height="7" stroke="{accent}" stroke-width="1.6" fill="none"/>',
    'dock-projects': '<path d="M5 9 Q5 7 7 7 L12 7 L14 9 L25 9 Q27 9 27 11 L27 24 Q27 26 25 26 L7 26 Q5 26 5 24 Z" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M10 15 L22 15 M10 19 L18 19" stroke="{green}" stroke-width="1.6" stroke-linecap="round"/>',
    'dock-settings': '<circle cx="16" cy="16" r="4" stroke="{accent}" stroke-width="1.6" fill="none"/><path d="M16 5 L16 8 M16 24 L16 27 M5 16 L8 16 M24 16 L27 16 M8.2 8.2 L10.3 10.3 M21.7 21.7 L23.8 23.8 M23.8 8.2 L21.7 10.3 M10.3 21.7 L8.2 23.8" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/>',
    'dock-account': '<circle cx="16" cy="16" r="11" stroke="{purple}" stroke-width="1.6" fill="none"/><circle cx="16" cy="13" r="3.5" stroke="{purple}" stroke-width="1.6" fill="none"/><path d="M9.5 23 Q16 18 22.5 23" stroke="{purple}" stroke-width="1.6" stroke-linecap="round" fill="none"/>',
    # ---- tab 3 ----
    'tab-chat': '<path d="M6 8 Q6 5 9 5 L23 5 Q26 5 26 8 L26 18 Q26 21 23 21 L12 21 L7 25 L7 21 Q6 21 6 18 Z" stroke="{blue}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M10 11 L22 11 M10 15 L18 15" stroke="{blue}" stroke-width="1.6" stroke-linecap="round"/>',
    'tab-preview': '<path d="M4 16 Q16 6 28 16 Q16 26 4 16 Z" stroke="{accent}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><circle cx="16" cy="16" r="4" stroke="{accent}" stroke-width="1.6" fill="none"/><circle cx="16" cy="16" r="1.5" fill="{accent}"/>',
    'tab-files': '<path d="M8 5 L20 5 L25 10 L25 27 L8 27 Z" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M20 5 L20 10 L25 10" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M12 15 L21 15 M12 19 L19 19" stroke="{green}" stroke-width="1.6" stroke-linecap="round"/>',
    # ---- set 17 ----
    'set-general': '<rect x="5" y="6" width="22" height="20" rx="3" stroke="{accent}" stroke-width="1.6" fill="none"/><path d="M9 12 L23 12 M9 17 L23 17 M9 22 L17 22" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/><circle cx="20" cy="12" r="2" fill="{bg}" stroke="{accent}" stroke-width="1.3"/><circle cx="13" cy="17" r="2" fill="{bg}" stroke="{accent}" stroke-width="1.3"/>',
    'set-appearance': '<ellipse cx="15" cy="16" rx="10" ry="8" stroke="{accent}" stroke-width="1.6" fill="none"/><circle cx="11" cy="14" r="1.6" fill="{blue}"/><circle cx="16" cy="12" r="1.6" fill="{red}"/><circle cx="20" cy="15" r="1.6" fill="{green}"/><path d="M22 20 L27 25" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/>',
    'set-model': '<rect x="9" y="9" width="14" height="14" rx="2" stroke="{blue}" stroke-width="1.6" fill="none"/><path d="M12 9 L12 6 M16 9 L16 6 M20 9 L20 6 M12 23 L12 26 M16 23 L16 26 M20 23 L20 26 M9 12 L6 12 M9 16 L6 16 M9 20 L6 20 M23 12 L26 12 M23 16 L26 16 M23 20 L26 20" stroke="{blue}" stroke-width="1.3" stroke-linecap="round"/><path d="M13 14 Q16 12 19 14 M13 18 Q16 16 19 18" stroke="{blue}" stroke-width="1.3" stroke-linecap="round" fill="none"/>',
    'set-browser': '<circle cx="16" cy="14" r="9" stroke="{green}" stroke-width="1.6" fill="none"/><path d="M9 12 Q13 10 16 13 Q19 16 23 13 M10 17 Q14 19 17 17" stroke="{green}" stroke-width="1.3" stroke-linecap="round" fill="none"/><path d="M16 23 L16 26 M11 27 L21 27" stroke="{green}" stroke-width="1.6" stroke-linecap="round"/>',
    'set-permissions': '<circle cx="11" cy="11" r="5" stroke="{red}" stroke-width="1.6" fill="none"/><path d="M14.5 14.5 L24 24 M20 20 L23 17 M22 22 L25 19" stroke="{red}" stroke-width="1.6" stroke-linecap="round"/>',
    'set-personalization': '<rect x="6" y="7" width="20" height="18" rx="3" stroke="{accent}" stroke-width="1.6" fill="none"/><circle cx="12" cy="13" r="3" stroke="{blue}" stroke-width="1.4" fill="none"/><path d="M18 12 L23 12 M18 16 L22 16" stroke="{accent}" stroke-width="1.4" stroke-linecap="round"/><path d="M20 22 L25 27" stroke="{accent}" stroke-width="1.4" stroke-linecap="round"/>',
    'set-behavior': '<rect x="9" y="11" width="14" height="12" rx="2.5" stroke="{blue}" stroke-width="1.6" fill="none"/><circle cx="13.5" cy="16" r="1.4" fill="{blue}"/><circle cx="18.5" cy="16" r="1.4" fill="{blue}"/><path d="M16 11 L16 7 M14 7 L18 7" stroke="{blue}" stroke-width="1.4" stroke-linecap="round"/><path d="M20 20 L25 25" stroke="{accent}" stroke-width="1.4" stroke-linecap="round"/>',
    'set-memory': '<path d="M16 6 Q22 6 23 12 Q24 17 20 19 L20 24 Q20 26 18 26 L14 26 Q12 26 12 24 L12 19 Q8 17 9 12 Q10 6 16 6 Z" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M13 12 Q16 10 19 12 M13 16 Q16 14 19 16" stroke="{green}" stroke-width="1.3" stroke-linecap="round" fill="none"/>',
    'set-subagents': '<rect x="6" y="12" width="10" height="10" rx="2" stroke="{blue}" stroke-width="1.4" fill="none"/><circle cx="9" cy="16" r="1.1" fill="{blue}"/><circle cx="13" cy="16" r="1.1" fill="{blue}"/><path d="M11 12 L11 9" stroke="{blue}" stroke-width="1.3" stroke-linecap="round"/><rect x="18" y="15" width="8" height="8" rx="2" stroke="{accent}" stroke-width="1.4" fill="none"/><circle cx="20.5" cy="18.5" r="1" fill="{accent}"/><circle cx="23.5" cy="18.5" r="1" fill="{accent}"/><path d="M22 15 L22 12.5" stroke="{accent}" stroke-width="1.3" stroke-linecap="round"/>',
    'set-plugin': '<rect x="7" y="16" width="9" height="9" rx="2" stroke="{blue}" stroke-width="1.4" fill="none"/><rect x="16" y="16" width="9" height="9" rx="2" stroke="{red}" stroke-width="1.4" fill="none"/><rect x="11.5" y="7" width="9" height="9" rx="2" stroke="{accent}" stroke-width="1.4" fill="none"/>',
    'set-mcp': '<path d="M8 10 Q8 8 10 8 L13 8 Q15 8 15 10 L15 13 Q15 15 17 15 L20 15 Q22 15 22 17 L22 20 Q22 22 20 22 L17 22 Q15 22 15 20 L15 17" stroke="{accent}" stroke-width="1.6" stroke-linecap="round" fill="none"/><rect x="5" y="7" width="5" height="6" rx="1.5" stroke="{blue}" stroke-width="1.3" fill="none"/><rect x="20" y="17" width="5" height="6" rx="1.5" stroke="{accent}" stroke-width="1.3" fill="none"/>',
    'set-skill': '<path d="M9 23 L21 11" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/><path d="M21 11 L24 8" stroke="{accent}" stroke-width="1.6" stroke-linecap="round"/><path d="M22 6 L23 9 L26 10 L23 11 L22 14 L21 11 L18 10 L21 9 Z" stroke="{blue}" stroke-width="1.2" stroke-linejoin="round" fill="none"/><path d="M14 8 L14.6 10 L16.6 10.6 L14.6 11.2 L14 13.2 L13.4 11.2 L11.4 10.6 L13.4 10 Z" stroke="{text}" stroke-width="1.1" stroke-linejoin="round" fill="none"/>',
    'set-commands': '<rect x="6" y="7" width="20" height="18" rx="2.5" stroke="{blue}" stroke-width="1.6" fill="none"/><path d="M6 11 L26 11" stroke="{blue}" stroke-width="1.3"/><circle cx="9" cy="9" r="0.9" fill="{red}"/><circle cx="12" cy="9" r="0.9" fill="{accent}"/><circle cx="15" cy="9" r="0.9" fill="{green}"/><path d="M10 16 L13 19 L10 22 M15 22 L20 22" stroke="{text}" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" fill="none"/>',
    'set-hooks': '<circle cx="16" cy="8" r="2.5" stroke="{green}" stroke-width="1.4" fill="none"/><path d="M16 10.5 L16 24 M16 24 Q16 27 12 27 Q9 27 9 24 M16 24 Q16 27 20 27 Q23 27 23 24" stroke="{green}" stroke-width="1.6" stroke-linecap="round" fill="none"/><path d="M11 15 L21 15" stroke="{green}" stroke-width="1.4" stroke-linecap="round"/>',
    'set-usage': '<path d="M7 25 L25 25" stroke="{text}" stroke-width="1.4" stroke-linecap="round"/><rect x="9" y="15" width="4" height="10" stroke="{blue}" stroke-width="1.4" fill="none"/><rect x="15" y="10" width="4" height="15" stroke="{green}" stroke-width="1.4" fill="none"/><rect x="21" y="18" width="4" height="7" stroke="{accent}" stroke-width="1.4" fill="none"/><path d="M9 12 L14 8 L19 11 L25 6" stroke="{red}" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" fill="none"/>',
    'set-projects': '<rect x="7" y="7" width="18" height="6" rx="1.5" stroke="{text}" stroke-width="1.4" fill="none"/><rect x="7" y="15" width="18" height="6" rx="1.5" stroke="{text}" stroke-width="1.4" fill="none"/><rect x="7" y="23" width="18" height="4" rx="1.5" stroke="{text}" stroke-width="1.4" fill="none"/><circle cx="16" cy="10" r="1.3" fill="{red}"/><circle cx="16" cy="18" r="1.3" fill="{red}"/><circle cx="16" cy="25" r="1.1" fill="{red}"/>',
    'set-archives': '<path d="M7 12 L7 25 Q7 27 9 27 L23 27 Q25 27 25 25 L25 12" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><path d="M6 12 L26 12 L24 8 L8 8 Z" stroke="{green}" stroke-width="1.6" stroke-linejoin="round" fill="none"/><rect x="12" y="16" width="8" height="5" rx="1" stroke="{text}" stroke-width="1.3" fill="none"/>',
    # ---- browser 2 ----
    'browser-screenshot': '<rect x="5" y="10" width="22" height="16" rx="3" stroke="{blue}" stroke-width="1.6" fill="none"/><circle cx="16" cy="18" r="5" stroke="{blue}" stroke-width="1.6" fill="none"/><circle cx="16" cy="18" r="2" stroke="{blue}" stroke-width="1.3" fill="none"/><path d="M11 10 L12 7 L20 7 L21 10" stroke="{blue}" stroke-width="1.4" stroke-linejoin="round" fill="none"/><rect x="19" y="4" width="8" height="6" rx="1" stroke="{accent}" stroke-width="1.3" fill="none"/><path d="M21 7 L23 8.5 L25 6" stroke="{accent}" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round" fill="none"/>',
    'browser-record': '<rect x="5" y="11" width="18" height="13" rx="3" stroke="{green}" stroke-width="1.6" fill="none"/><circle cx="14" cy="17.5" r="4" stroke="{green}" stroke-width="1.6" fill="none"/><circle cx="14" cy="17.5" r="1.6" stroke="{green}" stroke-width="1.2" fill="none"/><path d="M23 14 L28 11 L28 24 L23 21 Z" stroke="{green}" stroke-width="1.4" stroke-linejoin="round" fill="none"/><circle cx="8" cy="8" r="2" fill="{red}"/>',
}

# 图标顺序（28 个）
ORDER = [
    'dock-new-task','dock-workflow','dock-market','dock-projects','dock-settings','dock-account',
    'tab-chat','tab-preview','tab-files',
    'set-general','set-appearance','set-model','set-browser','set-permissions',
    'set-personalization','set-behavior','set-memory','set-subagents','set-plugin','set-mcp','set-skill','set-commands','set-hooks',
    'set-usage','set-projects','set-archives',
    'browser-screenshot','browser-record',
]

LABELS = {
    'dock-new-task':'新任务','dock-workflow':'工作流','dock-market':'插件市场','dock-projects':'项目','dock-settings':'设置','dock-account':'账号',
    'tab-chat':'对话','tab-preview':'预览','tab-files':'文件',
    'set-general':'常规','set-appearance':'外观','set-model':'模型','set-browser':'浏览器','set-permissions':'权限',
    'set-personalization':'个性化','set-behavior':'行为','set-memory':'记忆','set-subagents':'子智能体','set-plugin':'插件','set-mcp':'MCP','set-skill':'技能','set-commands':'命令','set-hooks':'钩子',
    'set-usage':'使用统计','set-projects':'项目管理','set-archives':'归档',
    'browser-screenshot':'截图','browser-record':'录屏',
}

def render_icon(icon_id, theme):
    path = ICONS[icon_id]
    for k, v in theme.items():
        path = path.replace('{' + k + '}', str(v))
    return path

def main():
    outdir = '/tmp/skins'
    os.makedirs(outdir, exist_ok=True)
    for tname, theme in THEMES.items():
        for icon_id in ORDER:
            path = render_icon(icon_id, theme)
            svg = f'''<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64" viewBox="0 0 32 32">
<rect x="0" y="0" width="32" height="32" rx="{theme['radius']}" fill="{theme['bg']}"/>
<g transform="translate(0,0)">
{path}
</g>
</svg>'''
            with open(f'{outdir}/{tname}__{icon_id}.svg', 'w') as f:
                f.write(svg)
    print(f'生成 {len(THEMES)} 套 × {len(ORDER)} 个 = {len(THEMES)*len(ORDER)} 个 SVG')
    print(f'输出目录: {outdir}')

if __name__ == '__main__':
    main()
