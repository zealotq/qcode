// 在这台手机上编安卓 App 的准备：shell 函数、给模型的技能、签名密钥（见 build-tools.mjs）。
// 要在服务端启动之前做——智能体第一次执行命令时就要能拿到这些函数，而生成密钥只能在还没有文件护栏的这个进程里做。
export const module = {
  id: "build-tools",
  name: "安卓构建工具",
  kind: "prepare",
  order: 41,
  marker: "ZCODE_SIGNING_DIR",
  reason: "aapt2/javac/d8/apksigner 的 shell 函数 + 给模型的技能 + 签名密钥，智能体第一次执行命令时就要拿到",
  revoke: "删 modules/build-tools/ + build-engine 的 build-tools.mjs + build-tools/",
  start: async ({ home, env, log }) => {
    const { prepareBuildTools } = await import("../../build-tools.mjs");
    prepareBuildTools({ home, signingDir: env.ZCODE_SIGNING_DIR, log });
  },
};