// 预置本地模型供应商（Qwen4-35B-A3B 去审核版，走 Tailscale）。
// 要在服务端启动之前做——服务端起来后界面就读 provider_config.json 了。
// 幂等：已有 qwen-local 就不动（用户改过不覆盖）。写失败不影响引擎启动。
export const module = {
  id: "qwen-provider",
  name: "本地模型供应商",
  kind: "prepare",
  order: 10,
  marker: "QCODE_QWEN",
  reason: "预置 Qwen4-35B-A3B 本地供应商（1M 上下文/视觉/推理/工具调用），服务端启动前写进 provider_config.json",
  revoke: "删 modules/qwen-provider/ + build-engine 的 qwen-provider.mjs",
  start: async ({ home, log }) => {
    const { ensureQwenProvider } = await import("../../qwen-provider.mjs");
    const result = ensureQwenProvider({ home, log });
    log(`qwen provider: ${result.reason}`);
  },
};