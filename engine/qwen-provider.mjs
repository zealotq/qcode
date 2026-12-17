// 预置本地模型供应商（qwen-provider，prepare 型、order=10——main.mjs 在 ensureConfigSnapshot 之前装配）。
//
// v30 开源清理：预置从「必写」改成 env 门控——ZCODE_QWEN_BASE_URL 设了才预置，没设跳过
//（开源用户在设置页自加 provider，或设 env 重启引擎）。已有 qwen-local 的设备走
// already-present 分支，不受影响。
//
// 端点三件：ZCODE_QWEN_BASE_URL（OpenAI 兼容 baseUrl）/ ZCODE_QWEN_API_KEY / ZCODE_QWEN_MODEL
//（模型 ID，默认 qwen4-v100）。key 的权威源：privacy 库 credential/v100-litellm。
//
// 上下文窗口 1M（对齐 Strata --max-context 1048576；引擎按 1M 拒绝超限，ZCode 按 1M 规划）。
//
// 落点：~/.zcode/v2/provider_config.json（ZCode 个人 provider 配置，格式照上游
// packages/provider/src/config/rule-data-schema.ts 与 tools/mock-provider.json 的先例）。
// 模型要同时列进 config.personalModelIds 和 modelConfigRules.providerModelRules——少了前者模型列表是空的。
// modelConfigRules 还要有 manualProviderModelRules（必填，personalModelConfigRulesSchema 是 .strict 的
// z.array 没有 optional）——缺了它 parsePersonalModelConfigRules 抛错，整个 personal 层降级为空配置，
// qwen-local 不进 registry，界面模型列表不显示（2026-12-08 真机 engine.log 实锤）。
//
// 幂等：providerRules 里已有 qwen-local 就整段不动（用户在设置里改过 baseUrl/Key 也不覆盖）；
// 没有才插入。defaultModelSelection 只在「还没有任何选择」或「已指向 qwen-local」时写，
// 用户选了别的模型就不抢。写文件用 tmp + rename 原子替换。
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";

const PROVIDER_ID = "qwen-local";
const MODEL_ID = process.env.ZCODE_QWEN_MODEL || "qwen4-v100";

/** 预置的供应商规则（personalProviderConfigRuleSchema）。 */
function qwenProviderRule() {
  return {
    providerId: PROVIDER_ID,
    providerName: "Qwen4-35B-A3B 去审核 (v100)",
    enabled: true,
    config: {
      group: "standard-personal",
      access: { type: "api-key", apiKey: process.env.ZCODE_QWEN_API_KEY || "" },
      api: { type: "openai-chat-completions", baseUrl: process.env.ZCODE_QWEN_BASE_URL || "" },
      personalModelIds: [MODEL_ID],
    },
  };
}

/** 预置的模型配置规则（providerModelConfigRuleSchema）：1M 上下文（对齐 Strata --max-context 1048576）、视觉、推理、工具调用。 */
function qwenModelRule() {
  return {
    providerId: PROVIDER_ID,
    modelId: MODEL_ID,
    config: {
      enabled: true,
      properties: {
        requiresMfjsToolSchema: false,
        contextWindow: 1048576,
        inputFormat: {
          supportsText: true,
          supportsImage: true,
          supportsVideo: false,
          supportsAudio: false,
          supportsPdf: false,
        },
        outputFormat: { supportsText: true },
        supportsToolCall: true,
        supportsJsonSchemaOutput: false,
        supportsNativeWebSearch: false,
        supportsMidConversationSystem: true,
      },
      optionSpecs: {
        // max=21000：请求侧上限。Ozn 直接取这个值当 Bii 的 baseline（min(它, ctx−usage−1000)），
        // 缓冲只有 1000 tokens，取太大（32768）时估算偏差 1.5% 就撞上下限（400 实锤，256K 时代）。
        // 21000 = ZCode 压缩预留下限（Drc）。1M 上下文下 Bii = min(21000, 1M−usage−1000)，
        // 常规会话轻松容纳；长会话（>1M−21K）才会逼 Bii 钳制，reactive compact 兜底。
        maxOutputTokens: { max: 21000, map: "{\"max_tokens\": maxOutputTokens}" },
      },
    },
  };
}

/**
 * 把 qwen-local 供应商预置进 provider_config.json。返回 { changed, reason }。
 * 文件不存在/读不出 → 用空骨架；已有 qwen-local → 不动；写失败抛错由调用方记日志。
 */
export function ensureQwenProvider({ home, log = () => {} }) {
  const file = join(home, ".zcode", "v2", "provider_config.json");
  let data;
  if (existsSync(file)) {
    try {
      data = JSON.parse(readFileSync(file, "utf8"));
    } catch (error) {
      log(`qwen provider: cannot parse ${file} (${error.message}); starting from an empty config`);
      data = undefined;
    }
  }
  if (!data || typeof data !== "object") data = { schemaVersion: 1, config: {} };
  const config = (data.config = data.config || {});
  const providerConfig = (config.providerConfigRules = config.providerConfigRules || {});
  const providerRules = (providerConfig.providerRules = providerConfig.providerRules || []);
  const modelConfig = (config.modelConfigRules = config.modelConfigRules || {});
  const providerModelRules = (modelConfig.providerModelRules = modelConfig.providerModelRules || []);
  // manualProviderModelRules 是 personalModelConfigRulesSchema 的必填字段（z.array 没有 optional + .strict）：
  // 缺了它 parsePersonalModelConfigRules 直接抛错 → 整个 personal 层降级为空配置 → qwen-local 不进 registry
  // → 界面模型列表不显示（2026-12-08 真机 engine.log 实锤："Personal Provider Config 加载失败…manualProviderModelRules"）。
  // 已有就保留（用户可能加过手动模型规则），没有才补空数组。
  if (!Array.isArray(modelConfig.manualProviderModelRules)) {
    modelConfig.manualProviderModelRules = [];
  }

  // 已有 qwen-local 供应商 → 整段不动（用户改过不覆盖）。
  if (providerRules.some(rule => rule && rule.providerId === PROVIDER_ID)) {
    return { changed: false, reason: "already present" };
  }

  // v30 开源清理：env 门控——ZCODE_QWEN_BASE_URL 没设就不预置（否则写进一个死端点的 provider）。
  if (!process.env.ZCODE_QWEN_BASE_URL) {
    log("qwen-provider: ZCODE_QWEN_BASE_URL 未设，跳过预置（设置页自加 provider，或设 env 重启引擎）");
    return { changed: false, reason: "no env" };
  }

  providerRules.push(qwenProviderRule());
  // 模型配置规则：同一 provider/model 不重复加。
  if (!providerModelRules.some(rule => rule && rule.providerId === PROVIDER_ID && rule.modelId === MODEL_ID)) {
    providerModelRules.push(qwenModelRule());
  }
  // 默认模型选择：还没有选择、或已指向 qwen-local 时写；用户选了别的模型就不抢。
  const selection = config.defaultModelSelection;
  if (!selection || (selection.providerId === PROVIDER_ID && selection.modelId === MODEL_ID)) {
    config.defaultModelSelection = { providerId: PROVIDER_ID, modelId: MODEL_ID };
  }

  mkdirSync(dirname(file), { recursive: true });
  const tmp = `${file}.tmp`;
  writeFileSync(tmp, JSON.stringify(data, null, 2) + "\n");
  renameSync(tmp, file);
  log(`qwen provider: preset ${PROVIDER_ID}/${MODEL_ID} into provider_config.json`);
  return { changed: true, reason: "preset" };
}