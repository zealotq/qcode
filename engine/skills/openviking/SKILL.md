---
name: openviking
description: 用 OpenViking 记忆库（viking://）查历史经验、用户拍板过的事、以前踩过的坑，读记忆文件，把值得留存的结论写回去。开工先查、收尾写回时用这一组工具。
---

# OpenViking 记忆库

OpenViking 是用户的长期记忆库：记忆（memories）、资源（resources）、技能（skills）、规则（rules）都存在
`viking://` 地址下。这组工具（`ov_*`）把它代理进来了，十四个工具：

| 工具 | 做什么 | 关键参数 |
|---|---|---|
| `ov_find` | 语义检索（不带会话上下文），返回排序的记忆/资源/技能 | `query`、`limit`、`minScore`、`contextType` |
| `ov_search` | 检索（带会话上下文和意图分析）；`mode=context` 返回可注入的上下文块 | `query`、`mode`、`maxTokens` |
| `ov_rule_search` | 按任务上下文检索生效的规则（Rules） | `taskContext`、`threshold` |
| `ov_read` | 读一个或几个 viking:// 文件 | `uri` 或 `uris`、`offset`、`limit` |
| `ov_list` | 列一个目录下的条目 | `uri`、`recursive`、`sortBy` |
| `ov_tree` | 看目录的递归树 | `uri`、`levelLimit` |
| `ov_grep` | 在文件里按正则搜内容 | `uri`、`pattern` |
| `ov_glob` | 按文件名模式找文件 | `pattern`、`uri` |
| `ov_remember` | 把信息提交给长期记忆抽取 | `messages` |
| `ov_write` | 往 viking:// 文件写文本 | `uri`、`content`、`mode` |
| `ov_edit` | 改文件里的一段（oldString 一字不差） | `uri`、`oldString`、`newString` |
| `ov_forget` | 永久删除一个地址（**要用户确认**） | `uri`、`recursive` |
| `ov_download` | 拿二进制文件的临时下载 URL | `uri` |
| `ov_health` | 看服务端健不健康 | 无 |

## 基本做法

1. **开工先查**：接到一个任务，先 `ov_find`（查询词 = 任务主题）；有具体任务上下文时再 `ov_rule_search`
   （把任务目标、对象、打算做什么、已知事实写进 `taskContext`）。返回的规则是约束不是证据——用之前核对
   每条的 `applies_when` 和 `exception`。
2. **命中了就读**：`ov_find` 返回的是摘要和分数，要看全文用 `ov_read`（uri 就是结果里给的）。
3. **收尾写回**：修完一个东西、学到可复用的结论，用 `ov_remember` 写回，**一条就够，不灌水**。
   消息格式：`[{"role": "user", "content": "…"}, {"role": "assistant", "content": "…"}]`。
4. 检索没结果时明说「检索无果」再继续，不要硬编。

## 连接配置

连接信息在 `~/.zcode/openviking.json`（只有 App 自己读得到）：

```json
{ "url": "http://<ov 主机>:1933/mcp", "api_key": "<OV 的 API key>", "account": "default", "user": "<用户名>" }
```

- `api_key` 在 OV 服务端的 `~/.openviking/ov.conf` 里，叫 `root_api_key`。
- **首跑 seed**：引擎的 openviking 模块在文件不存在时写一份连接模板（值取环境变量 ZCODE_OV_*，没设就为空 = 等用户填）；url 空着时工具回「还没有配置 OpenViking 的连接」。文件已存在就不动——用户改过的值、或环境变量，都优先于 seed。
- 文件不存在或字段不全时（seed 被删、换了部署），工具会回一句「还没有配置 OpenViking 的连接」——把这句话转告用户，
  让用户补上（或者用户直接给你四个值，你写进这个文件，**不要在对话里重复 api_key**）。
- 环境变量 `ZCODE_OV_URL` / `ZCODE_OV_API_KEY` / `ZCODE_OV_ACCOUNT` / `ZCODE_OV_USER` 可以覆盖（排查用）。

## 注意

- `ov_forget` 删除不可逆：删之前先问用户。
- `ov_download` 只给 URL 不给内容：拿到后用 curl 下载（files/bin 自带）：
  `curl -fL -o <本地路径> <url>`
  （URL 一次性，不用带 key；本地路径要在工作区或 Download 里，过文件护栏。）
- 管理类的工具（用户管理、ACL、privacy、add_resource、add_skill、watch）没代理进来——那些在电脑上的
  `ov` CLI 或 WorkBuddy 侧做。
- 排查时设 `ZCODE_OV_TRACE=1` 可以把每次调用的参数和结果打到标准错误（手机上没人收，平时没输出）。