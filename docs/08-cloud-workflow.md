# 08 云端工作流：豆包云电脑写码 + CUA 派单 + PR 回 GitHub + Actions 构建

> 状态：已确认（2027-01-02）。适用仓库：wangzifan123/study-companion。

## 1. 目标
编码与构建全部在云端完成；本机不装模拟器、不做本地构建。子代理通过 Computer Use 在后台操作本机豆包客户端，让豆包在它的云电脑里写代码；代码经 PR 回到 GitHub，由 GitHub Actions 构建 APK；用户下载到手机人工验证，发现问题再回到代码层修改。

## 2. 角色
- 主控（DSH 根会话）：拆任务、维护 Timeline、派单、审 PR、盯 CI、合并、发 APK、与用户对接。
- CUA 派单子代理：用 Computer Use 在后台操作本机豆包客户端（新对话发任务、轮询回复、带回 PR 链接与摘要）。
- 豆包云电脑：在豆包工作「云端运行」+ 项目 (╯‵□′)╯︵┻━┻ + 模型 DeepSeek V4.1 Flash 中执行 clone / 切分支 / 写码 / 测试 / commit / push / gh pr create。
- GitHub Actions：PR 上跑单测 + assembleDebug + 上传 APK artifact；tag 发 Release 附 APK。
- 用户：手机安装 APK 人工验证并反馈。

## 3. 一轮闭环
1. 用户提需求/反馈 → 主控拆任务（分支名、目标、验收标准、约束，写入 Timeline；需要时建 GitHub Issue）。
2. 主控派 CUA 子代理 → 在豆包项目 (╯‵□′)╯︵┻━┻ 里新开对话，发送任务说明。
3. 豆包云电脑：更新仓库 → 切分支 → 写代码 → 跑 ./gradlew testDebugUnitTest → commit → push → gh pr create（描述含任务、改动、验证）。
4. 子代理轮询豆包回复，拿到 PR 链接/摘要 → 回报主控。
5. 主控审 PR diff 与 CI：不过关 → 意见发回豆包修改；过关 → 合并。
6. Actions 构建 APK → 用户从 Actions artifact 或 Release 下载安装验证。
7. 用户反馈 → 回到第 1 步。

## 4. 约定
- 不直接推 main；一次任务 = 一个分支 = 一个 PR（feat/*、fix/*、docs/*）。
- 云电脑 git 身份：YuezhengLing-0412 <107299289+wangzifan123@users.noreply.github.com>。
- 一个豆包窗口同一时间只接一个任务（串行）；CUA 用无障碍树 + 窗口级操作（后台、不抢焦点），不依赖截图。
- 本机不装模拟器、不做本地构建；本地只做文档/轻量检查。
- 子代理超时（默认 20 分钟）或卡住 → 回报主控，由主控决定重试 / 拆分 / 询问用户。
- 合并前必须 CI 通过；合并方式沿用仓库现状（merge commit）。
- 每次合并/推送 main 后：主控等 Android CI 绿 → 下载 `peixue-debug-apk` artifact → `adb -s <用户设备> install -r` 安装到用户手机；若签名不一致：用 run-as tar 备份数据 → 卸载 → 安装 → 恢复 → 启动。
- 固定 debug 签名：`keystore/peixue-debug.keystore`（storePassword/keyPassword=android，alias=androiddebugkey），debug 构建类型使用它，保证每次构建签名一致。
- 豆包新对话默认「本地运行」，派单前需切回「在云端运行」。

## 5. 已探测的云电脑环境（2027-01-02）
- Ubuntu 22.04.5 x86_64（内核 6.6.95），2 核 / 3.9 GiB 内存 / 10T 磁盘，工作目录 /home/user/Doubao/chats/<会话 id>。
- 已装：git 2.34.1、gh、curl、wget、python3.12、node22、npm、java、chromium + playwright（DISPLAY=:99.0）；adb 未装（~/android-sdk 存在，本工作流不需要）。
- gh 已登录 wangzifan123（scopes：gist, read:org, repo；仓库权限 admin/maintain/push）；公开仓库 clone 成功到 ~/peixue-probe（HEAD 9d476a9）。
- 已知坑：git 提交身份未设（需 git config --global 设置，否则 commit 报 Committer identity unknown）；环境变量 GITHUB_TOKEN 无效（401），用 gh 自身凭据即可。

## 6. 待定 / 风险
- 每个任务新开对话后云电脑工作目录是否相同（/home/user/Doubao/chats/<会话 id>）需再验证；clone 目标固定用 ~/peixue-probe。
- 豆包对风险操作可能请求确认，CUA 子代理需处理确认按钮。
- 豆包回复耗时不确定，子代理轮询需设上限。
