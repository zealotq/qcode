// 内置技能：engine/skills/ 下的正式文件，装到用户的技能目录，装完就是开启的。
// 名单见 builtin-skills.mjs（事实源 tools/test-builtin-skills.cjs）——不写死数字，数字会过时。
// 要在服务端启动之前做——智能体一开始会话就读技能目录。
export const module = {
  id: "builtin-skills",
  name: "内置技能",
  kind: "prepare",
  order: 40,
  marker: "QCODE_SKILLS",
  reason: "engine/skills/ 的 SKILL.md 装到 ~/.zcode/skills/，智能体一开始会话就读技能目录",
  revoke: "删 modules/builtin-skills/ + build-engine 的 builtin-skills.mjs + skills/",
  start: async ({ home, engineDir, log }) => {
    const { installBuiltinSkills } = await import("../../builtin-skills.mjs");
    const installed = installBuiltinSkills({ home, engineDir, log: () => {} });
    log(`builtin skills: ${installed.map(skill => `${skill.name}${skill.changed ? " (installed)" : ""}`).join(", ")}`);
  },
};