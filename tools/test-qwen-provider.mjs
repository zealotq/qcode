// qwen-provider.mjs 的离线测试：临时目录模拟 home，验证预置逻辑的五种情况。
//   node tools/test-qwen-provider.mjs
// v30 开源清理：预置改成 env 门控（ZCODE_QWEN_BASE_URL 设了才预置）——情况 1-4 带着 env 跑
//（预置路径，断言用测试值不用真 key），情况 5 验没 env 时跳过不写文件。
import { mkdtempSync, readFileSync, writeFileSync, mkdirSync, existsSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import assert from "node:assert";
import { ensureQwenProvider } from "../engine/qwen-provider.mjs";

process.env.ZCODE_QWEN_BASE_URL = "http://1.2.3.4:8090/v1";
process.env.ZCODE_QWEN_API_KEY = "sk-test-key";

const root = mkdtempSync(join(tmpdir(), "qwen-provider-test-"));
let passed = 0;
function ok(name, fn) {
  fn();
  passed++;
  console.log(`  ✓ ${name}`);
}

try {
  // 情况 1：文件不存在 → 用空骨架，插入 qwen-local + 模型规则 + defaultModelSelection。
  const home1 = join(root, "h1");
  mkdirSync(join(home1, ".zcode", "v2"), { recursive: true });
  const r1 = ensureQwenProvider({ home: home1 });
  ok("文件不存在 → 预置", () => {
    assert.equal(r1.changed, true);
    const data = JSON.parse(readFileSync(join(home1, ".zcode", "v2", "provider_config.json"), "utf8"));
    assert.equal(data.schemaVersion, 1);
    const rules = data.config.providerConfigRules.providerRules;
    assert.equal(rules.length, 1);
    assert.equal(rules[0].providerId, "qwen-local");
    assert.equal(rules[0].config.api.baseUrl, "http://1.2.3.4:8090/v1");
    assert.equal(rules[0].config.access.apiKey, "sk-test-key");
    assert.deepEqual(rules[0].config.personalModelIds, ["qwen4-v100"]);
    const modelRules = data.config.modelConfigRules.providerModelRules;
    assert.equal(modelRules.length, 1);
    assert.equal(modelRules[0].modelId, "qwen4-v100");
    assert.equal(modelRules[0].config.properties.contextWindow, 1048576);
    assert.equal(modelRules[0].config.properties.inputFormat.supportsImage, true);
    // max=21000：请求侧上限（Ozn 直接取它当 Bii baseline，缓冲仅 1000 tokens；256K 时代 32768 实锤撞限）。
    assert.equal(modelRules[0].config.optionSpecs.maxOutputTokens.max, 21000);
    // manualProviderModelRules 必填（personalModelConfigRulesSchema .strict）：缺了它整个 personal 层降级为空。
    assert.deepEqual(data.config.modelConfigRules.manualProviderModelRules, []);
    assert.deepEqual(data.config.defaultModelSelection, { providerId: "qwen-local", modelId: "qwen4-v100" });
  });

  // 情况 2：已有 qwen-local → 不动（幂等）。
  const home2 = join(root, "h2");
  mkdirSync(join(home2, ".zcode", "v2"), { recursive: true });
  ensureQwenProvider({ home: home2 });
  // 模拟用户改过 baseUrl。
  const file2 = join(home2, ".zcode", "v2", "provider_config.json");
  const data2 = JSON.parse(readFileSync(file2, "utf8"));
  data2.config.providerConfigRules.providerRules[0].config.api.baseUrl = "http://1.2.3.4:9999/v1";
  writeFileSync(file2, JSON.stringify(data2, null, 2));
  const r2 = ensureQwenProvider({ home: home2 });
  ok("已有 qwen-local → 不覆盖", () => {
    assert.equal(r2.changed, false);
    const after = JSON.parse(readFileSync(file2, "utf8"));
    assert.equal(after.config.providerConfigRules.providerRules[0].config.api.baseUrl, "http://1.2.3.4:9999/v1");
    assert.equal(after.config.providerConfigRules.providerRules.length, 1);
  });

  // 情况 3：已有别的 provider（GLM）+ 用户选了别的默认模型 → 插入 qwen-local，保留 GLM，不抢默认选择。
  const home3 = join(root, "h3");
  mkdirSync(join(home3, ".zcode", "v2"), { recursive: true });
  const glm = {
    schemaVersion: 1,
    config: {
      providerConfigRules: {
        providerRules: [{
          providerId: "bigmodel",
          providerName: "BigModel",
          enabled: false,
          config: {
            group: "standard-personal",
            access: { type: "api-key", apiKey: "glm-key" },
            api: { type: "openai-chat-completions", baseUrl: "https://open.bigmodel.cn/api/paas/v4" },
            personalModelIds: ["glm-5.3"],
          },
        }],
      },
      modelConfigRules: {
        providerModelRules: [{ providerId: "bigmodel", modelId: "glm-5.3", config: { enabled: false, properties: {} } }],
        manualProviderModelRules: [],
      },
      defaultModelSelection: { providerId: "bigmodel", modelId: "glm-5.3" },
    },
  };
  writeFileSync(join(home3, ".zcode", "v2", "provider_config.json"), JSON.stringify(glm, null, 2));
  const r3 = ensureQwenProvider({ home: home3 });
  ok("已有 GLM + 用户选了 GLM → 插入 qwen-local，保留 GLM，不抢默认", () => {
    assert.equal(r3.changed, true);
    const after = JSON.parse(readFileSync(join(home3, ".zcode", "v2", "provider_config.json"), "utf8"));
    const rules = after.config.providerConfigRules.providerRules;
    assert.equal(rules.length, 2);
    assert.equal(rules[0].providerId, "bigmodel");
    assert.equal(rules[1].providerId, "qwen-local");
    // 默认选择还是 bigmodel（用户选了别的，不抢）。
    assert.deepEqual(after.config.defaultModelSelection, { providerId: "bigmodel", modelId: "glm-5.3" });
    // 模型规则两条都在。
    assert.equal(after.config.modelConfigRules.providerModelRules.length, 2);
  });

  // 情况 4：文件是坏 JSON → 从空骨架重建（不炸）。
  const home4 = join(root, "h4");
  mkdirSync(join(home4, ".zcode", "v2"), { recursive: true });
  writeFileSync(join(home4, ".zcode", "v2", "provider_config.json"), "{ broken json !!!");
  const r4 = ensureQwenProvider({ home: home4 });
  ok("坏 JSON → 从空骨架重建", () => {
    assert.equal(r4.changed, true);
    const after = JSON.parse(readFileSync(join(home4, ".zcode", "v2", "provider_config.json"), "utf8"));
    assert.equal(after.config.providerConfigRules.providerRules.length, 1);
    assert.equal(after.config.providerConfigRules.providerRules[0].providerId, "qwen-local");
  });

  // 情况 5：ZCODE_QWEN_BASE_URL 没设 → 跳过预置（不写文件，开源用户设置页自加 provider）。
  delete process.env.ZCODE_QWEN_BASE_URL;
  delete process.env.ZCODE_QWEN_API_KEY;
  const home5 = join(root, "h5");
  mkdirSync(join(home5, ".zcode", "v2"), { recursive: true });
  const r5 = ensureQwenProvider({ home: home5 });
  ok("没 env → 跳过预置不写文件", () => {
    assert.equal(r5.changed, false);
    assert.equal(r5.reason, "no env");
    assert.equal(existsSync(join(home5, ".zcode", "v2", "provider_config.json")), false);
  });

  console.log(`\n${passed}/5 通过`);
} finally {
  rmSync(root, { recursive: true, force: true });
}