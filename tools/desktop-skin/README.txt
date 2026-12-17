QCode 皮肤注入壳（桌面版 ZCode 4.2.0）

工作方式
  Electron 启动时优先找 resources/app.asar；这里把原 app.asar（连同 .unpacked）
  挪进 resources/orig/（必须保持 .asar 结尾才能被当归档加载），于是落到本目录
  （resources/app），由 main.js 先挂好 CSS 注入，再加载 ../orig/app.asar/out/main/index.js（原应用，内容未改）。

文件
  main.js        挂注入、转交原应用
  omarchy.css    Zai Dark 槽 = Omarchy，Zai Light 槽 = Omarchy 浅色
  gruvbox.css    Gruvbox（同时盖住深浅两个槽）

切换皮肤（桌面版里 Ctrl+Shift+I 开 DevTools，控制台执行）
  qcodeSkin('omarchy')   默认
  qcodeSkin('gruvbox')
  qcodeSkin('off')       原样

还原（重启桌面版后生效）
  rm -rf resources/app
  mv resources/orig/app.asar resources/app.asar
  mv resources/orig/app.asar.unpacked resources/app.asar.unpacked

注意
  · 原应用内容一字未改，只是换了位置；~/.local/opt/ZCode 是指向 zcode-extract/opt/ZCode 的符号链接，同一份。
  · 桌面版自动更新若覆盖 resources/app.asar，壳子仍从 orig/app.asar 加载（版本会停在 4.2.0）；
    升级后把新包里的 app.asar 挪进 orig/ 即可。
