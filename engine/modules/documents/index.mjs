// 文档读取（docx/xlsx/pptx/pdf/rtf/odt/epub，以及 GBK 文本）：登记成一个 MCP 服务，只暴露一个工具。
// 要在服务端启动之前登记，智能体起来时才看得到。
export const module = {
  id: "documents",
  name: "文档读取",
  kind: "register",
  order: 30,
  marker: "QCODE_DOCUMENTS",
  reason: "read_document 工具（docx/xlsx/pptx/pdf/rtf/odt/epub + GBK），服务端启动前登记",
  revoke: "删 modules/documents/ + build-engine 的 documents/",
  tools: ["read_document"],
  mcpServer: "qcode_documents",
  start: async ({ home, nodeBin, engineDir, log }) => {
    const { registerDocumentsServer } = await import("../../documents/register.mjs");
    registerDocumentsServer({ home, nodeBin, engineDir, log });
  },
};