# XiOS 的 AI 协作

负责人决定产品和硬件，Codex 负责架构、教学和验收。设计复核优先用 Gemini 免费基础额度。Devin 本轮仅授权一项电脑端异常测试，Windows 上位机扩展和 V1.5 预研暂不派发。

根据[Devin 赠送规则](https://docs.devin.ai/admin/billing/chatgpt)，标准云机扣赠送额度，GPT 推理使用已绑定的 ChatGPT 方案。先检查会话的免费标志、Normal 模式和[用量页](https://app.devin.ai/settings/usage)，不购买点数、不开付费回退。即使云机仍有余额，也要节省模型额度。

## 已验证的能力

2026-12-25 在 Windows 上使用 Google Antigravity CLI 1.6.4，复用已有 Google 登录。Codex 可以发出文字问题、读取 Gemini 的答复，再按会话 ID 追问。当前接入方式是本机命令行。没有配置 Gemini MCP、后台派工或仓库访问。

**适合什么时候用**　当一个需求有多种理解时，让 Gemini 找一个可能暴露错误的例子。Codex 独立核算预期结果，负责人上板时验证。日常教学和简单改动无需重复调用。

| 轮次 | 提供的条件 | Gemini 的回答 | 本地复核 |
| --- | --- | --- | --- |
| 首问 | 第 0 秒收到有效数据，第 2 秒收到残缺数据，满 3 秒过期 | 第 3 秒过期 | 残缺数据不刷新最后有效时间，计时起点仍是第 0 秒 |
| 同一会话追问 | 只把门限改为 5 秒，不重发测试标识和时间线 | 正确复述标识，建议第 5 秒检查过期状态 | 若残缺数据错误地刷新计时，过期会推迟至第 7 秒。第 5 秒的检查能发现这类错误 |

这是一次文字通信测试。例题中的门限仅用于验证上下文，不改变产品需求，也不能代替板上实测。

## 后续复核方法

1. 从项目外的空目录运行 `agy`。本机未修改 PATH，Windows 默认用户安装位置为 `%LOCALAPPDATA%\agy\bin\agy.exe`。先用 `login --status`、`usage --json` 和 `models` 核实 Google 登录、剩余基础周额度和模型。遇到 API 密钥、按量计费、限额耗尽或无法核实的情况就停。
2. 仅使用免费基础额度。每轮都用 `--settings` 显式设置 `useG1Credits` 为 `false`，不启用充值、加购或付费回退。该设置只作用于本次调用，不改变其他应用的账户设置。[免费套餐与超额使用](https://antigravity.google/docs/plans/) · [命令行设置](https://antigravity.google/docs/cli/reference/)
3. 只发必要的脱敏文字。使用 `--no-server`、`--disable-slash-commands` 和严格的 `toolPermission` 策略 `strict`。在同一份设置的 `permissions.deny` 中拒绝 `read_file(*)`、`write_file(*)`、`command(*)`、`read_url(*)`、`execute_url(*)` 和 `mcp(*)`。CLI 提示旧规则 `unsandboxed(*)` 已无效，用 `command(*)` 拒绝命令执行。[权限说明](https://antigravity.google/docs/permissions/?tab=cli)
4. 用 `--model` 指定基础额度覆盖的模型，实测为 `gemini-4-hydrogen-low`。用 `-p` 发送问题并以 `--output-format json` 读取结果。追问用 `--conversation` 指定刚才返回的会话 ID，避免续接无关聊天。检查两轮状态、标识和推理结果，结束后再看额度。不要在仓库保存会话 ID 或登录资料。[多轮调用](https://antigravity.google/docs/cli/headless/)

## 电脑关机后如何继续

用有权限的 GitHub 账号在手机浏览器打开 [XiOS 私有仓库](https://github.com/ji1102/XiOS)，从首页进入[进度记录](进度.md)。手机能看到已推送的版本。关机后可继续讨论需求和验收方法，本机尚未推送的修改、Gemini CLI 和 USB 开发板需要回到电脑上使用。也可将下面这段摘要复制到手机上的新对话。

> XiOS（熹）V0.1 已有电脑预演和可编译固件，已下单待收货，目标为微雪 ESP32-S3-Touch-LCD-3.5-C。请先读 README 和进度记录，按最新状态讨论实物验收。只读，不派工、不付费。

### 安卓手机操作

1. 优先使用上方摘要。下图保留立项时的旧摘要，项目状态以最新进度记录为准。

   ![XiOS 立项阶段的纯文字摘要](XiOS-Android.png)

2. 在 [ChatGPT 安卓版](https://play.google.com/store/apps/details?id=com.openai.chatgpt)新建普通对话，粘贴摘要，补上要讨论的问题。确认手机上能看到这段文字后即可关机。回到电脑时，把手机上确定的结论带回项目对话。
3. 在 [Devin 安卓版](https://play.google.com/store/apps/details?id=ai.cognition.devin)或[网页版](https://app.devin.ai/)用原账号打开「连接 Codex」，找到以「熹云-26」开头的回复。该次测试对应提交 `ae0c6221c21b`，以后更新文档会改变提交编号。查看历史消息即可验证消息同步。

4. 在 ChatGPT 安卓版打开 Codex，新建云端任务并选择 `XiOS` 环境。历史验收回复的标识是「熹云-C26」。若只看到电脑名，先确认登录的是创建环境的账号，并切换到云端。可在[环境管理页](https://chatgpt.com/settings/codex-cloud)查看配置。

[Codex Cloud](https://help.openai.com/en/articles/20001545-using-codex-cloud) 的 XiOS 环境仅本人可用，连接器只授权 `ji1102/XiOS`，默认分支为 `main`。已限制 Git 只能访问选定仓库。云端虚拟环境提供 Python 3.12、psutil 和 pyserial，供采样和模拟串口测试使用。硬件烧录、Windows 串口和屏幕效果仍需实机验证。

[Devin 云端会话](https://docs.devin.ai/work-with-devin/devin-handoff)和 Codex Cloud 已分别读到私有仓库。两者独立运行，手机上选择其中一个即可，避免重复消耗额度。接近上限时先看[用量](https://chatgpt.com/settings/usage)，额度不足就等待重置，不开通自动充值或付费回退。

**关机验收**　保存电脑上的工作并正常关机后，用手机移动数据打开私有仓库，记下 `main` 最新提交的前 7 位。若已核实仍有免费或赠送额度，在对应云端会话发送下方问题。比较回复和 GitHub 实时显示的编号，记录测试时间和结果。如果要求购买、充值或使用本地电脑，停止测试。仅查看历史消息无法证明关机后能执行新任务。

> 只用当前云端环境和已有 GitHub 权限，读取 ji1102/XiOS 的 main 最新提交及 README.md，回复提交编号前 7 位和开发板 SKU。不修改文件、不派生任务、不连接本机、不付费。无法读取就说明原因并停止。

## 其他免费资源（仅留作调研记录）

以下按 2026-12-25 的官方说明整理，未开通或接入。具体资格和剩余额度以各自账号为准。

| 资源 | 适合 XiOS 的用途 | 免费范围及限制 |
| --- | --- | --- |
| [GitHub Copilot Student](https://docs.github.com/en/copilot/how-tos/copilot-on-github/set-up-copilot/enable-copilot/set-up-for-students) | 在编辑器里练习 C 和 Python | [学生认证入口](https://github.com/settings/education/benefits)。通过认证后需单独激活。学生版不限代码补全次数，智能体有额度，免费版和学生版均自动选模型。[计费说明](https://docs.github.com/en/copilot/concepts/billing-and-usage/individuals/billing) |
| [Mistral Vibe](https://docs.mistral.ai/vibe/code/cli) | 备选命令行助手 | [免费模式](https://docs.mistral.ai/admin/billing-usage/usage-limits)有每月试用量，不含通用 API。自动调用另需核实认证方式和费用。 |
| [Cloudflare Workers AI](https://developers.cloudflare.com/workers-ai/platform/pricing/) | V3 试做低频问答 | Workers Free 每天 10,000 Neurons，按算力计量，超限返回错误。部分模型需付费。 |
| [Vercel AI Gateway](https://vercel.com/docs/ai-gateway/pricing) | V3 比较不同模型的回答 | 免费层每月 5 美元调用额度，仅限指定模型。购买点数会转入付费层并失去月度免费额度。 |
