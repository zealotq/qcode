#!/bin/bash
# 真机验证 qwen-local 预置的模型为什么界面不显示（设备：AINOTE-A2Turbo / A2TBVT2CFAEBJ008863）。
# 用法：ZCODE_DEVICE=A2TBVT2CFAEBJ008863 tools/verify-qwen-modelview.sh
# 检查：① provider_config.json 真机内容 ② 引擎日志的 Personal Provider Config / qwen 痕迹
#       ③ modelView（ZCode 服务端 RPC）④ :python 进程 ⑤ python-bridge
set -u
S="${ZCODE_DEVICE:-A2TBVT2CFAEBJ008863}"
ADB="adb -s $S"
run() { $ADB shell "run-as com.qcode.zcode sh -c '$1'" 2>&1 | tr -d '\r'; }

echo "===== ① provider_config.json 真机内容 ====="
run 'cat files/home/.zcode/v2/provider_config.json' | python3 -c "
import json,sys
try:
    d=json.load(sys.stdin)
except Exception as e:
    print('解析失败:', e); sys.exit()
cfg=d.get('config',{})
pr=cfg.get('providerConfigRules',{}).get('providerRules',[])
print('providerRules:')
for r in pr:
    print('  ', r.get('providerId'), '|', r.get('providerName',''), '| enabled=', r.get('enabled'), '|', r.get('config',{}).get('api',{}).get('baseUrl',''))
    print('     personalModelIds=', r.get('config',{}).get('personalModelIds'))
mr=cfg.get('modelConfigRules',{}).get('providerModelRules',[])
print('providerModelRules:')
for r in mr:
    print('  ', r.get('providerId'), '/', r.get('modelId'), '| config.enabled=', r.get('config',{}).get('enabled'))
print('defaultModelSelection:', cfg.get('defaultModelSelection'))
"

echo
echo "===== ② 引擎日志的 Personal Provider Config / qwen / modelView 痕迹 ====="
run 'grep -iE "Personal Provider|provider config|qwen|modelView|model-view|recoverInvalid|加载失败|降级" files/logs/engine.log files/logs/engine.log.1 2>/dev/null' | head -25

echo
echo "===== ③ 引擎状态文件（pythonBridge / sshBridge）====="
run 'cat files/run/engine-status.json' | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('port:', d.get('port'), '| pid:', d.get('pid'), '| version:', d.get('version'))
print('pythonBridge:', d.get('pythonBridge'))
print('sshBridge:', d.get('sshBridge'))
" 2>&1

echo
echo "===== ④ :python 进程 ====="
$ADB shell "ps -A 2>/dev/null | grep -iE 'python|zcode'" 2>&1 | tr -d '\r' | head -8

echo
echo "===== ⑤ python-bridge.json ====="
run 'cat files/home/.zcode/python-bridge.json 2>/dev/null' | head -3

echo
echo "===== ⑥ ZCode 服务端的 modelView（RPC，经引擎的访问令牌）====="
# 引擎状态文件里有 port + token，经回环调 ZCode 服务端的模型目录 RPC。
PORT=$(run 'cat files/run/engine-status.json' | python3 -c "import json,sys; print(json.load(sys.stdin).get('port',0))" 2>/dev/null)
TOKEN=$(run 'cat files/run/engine-status.json' | python3 -c "import json,sys; print(json.load(sys.stdin).get('token',''))" 2>/dev/null)
echo "port=$PORT"
if [ -n "$PORT" ] && [ "$PORT" != "0" ]; then
  # 经 adb forward 把回环端口转到电脑，curl 调 modelView RPC。
  $ADB forward tcp:$PORT tcp:$PORT >/dev/null 2>&1
  curl -s -m 10 "http://127.0.0.1:$PORT/api/model-view" -H "Authorization: Bearer $TOKEN" 2>&1 | head -c 2000
  echo
  $ADB forward --remove tcp:$PORT >/dev/null 2>&1
fi