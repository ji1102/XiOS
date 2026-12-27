# 熹仔的协作约定

负责人决定玩法和硬件，负责真机体验。Codex 统筹、整合、复核与教学。开始前看现有改动，保护未提交工作，接续时只补读进度差异。

- Copilot 优先承担可独立验收的开发。每次派工前核对免费额度与超额支出阻止状态。只提供必要的脱敏内容。
- Gemini 可用于脱敏复核，按下方步骤限制免费额度。任何服务未能核实零额外支出就暂停该服务。
- 未经明确授权不创建云端任务、不公开、不付费、不烧录。不上传个人配置、蓝牙地址、密码、令牌或配对码。

## Gemini 复核方法

1. 从项目外的空目录运行 `agy`。本机未修改 PATH，Windows 默认用户安装位置为 `%LOCALAPPDATA%\agy\bin\agy.exe`。先用 `login --status`、`usage --json` 和 `models` 核实 Google 登录、剩余基础周额度和模型。遇到 API 密钥、按量计费、限额耗尽或无法核实的情况就停。
2. 仅使用免费基础额度。每轮都用 `--settings` 显式设置 `useG1Credits` 为 `false`，不启用充值、加购或付费回退。该设置只作用于本次调用，不改变其他应用的账户设置。[免费套餐与超额使用](https://antigravity.google/docs/plans/) · [命令行设置](https://antigravity.google/docs/cli/reference/)
3. 只发必要的脱敏文字。使用 `--no-server`、`--disable-slash-commands` 和严格的 `toolPermission` 策略 `strict`。在同一份设置的 `permissions.deny` 中拒绝 `read_file(*)`、`write_file(*)`、`command(*)`、`read_url(*)`、`execute_url(*)` 和 `mcp(*)`。CLI 提示旧规则 `unsandboxed(*)` 已无效，用 `command(*)` 拒绝命令执行。[权限说明](https://antigravity.google/docs/permissions/?tab=cli)
4. 用 `--model` 指定基础额度覆盖的模型，实测为 `gemini-4-hydrogen-low`。用 `-p` 发送问题并以 `--output-format json` 读取结果。追问用 `--conversation` 指定刚才返回的会话 ID，避免续接无关聊天。检查两轮状态、标识和推理结果，结束后再看额度。不要在仓库保存会话 ID 或登录资料。[多轮调用](https://antigravity.google/docs/cli/headless/)
