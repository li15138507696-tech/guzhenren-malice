# 《蛊界100天》野兽本能 · 第三切片验证报告

> 本页保留输入补丁的历史验证记录，不代表本机当前结果。本地接入与重测见[1.9.0接入记录](1.9.0-野兽本能接入.md)。

## 范围

- 基线：仓库 `1d4d4bc` 加已交付的第一、第二切片。目标 MC 1.21.1、Java 21、NeoForge 21.1.259。
- 运行时入口：专用测试模组中的 `hundredtest instinct`，要求空白、无在线玩家、无活动围攻的独立测试服，显式启用 JVM 参数 `-Dhundred.testInstinct=true`。正式 JAR 不含测试命令。
- 运行方式：真实服务端实体、GoalSelector、导航、伤害与死亡事件；玩家使用 FakePlayer。该套测试不评估真人战术平衡、长时负载或客户端显示。
- 功能修订限于测试揭露的目标共享和回撤行为；不扩 32 种兽潮候选池，不修改最终首领专用逻辑或默认安全门禁。

## 新增运行时断言

| 断言 | 夹具判定 |
|---|---|
| 低阶兽潮重伤 | 进入 `TACTICAL_RETREAT`；回撤路径和位置向百兽王靠拢；有效攻击目标仍存在 |
| 兽潮边界 | 在回撤中检查目标 40 格、锚点 96 格，靠近边界不选择越界路径；到达硬边界立即切回战斗 |
| 高阶重伤 | 万兽王和兽皇在重伤后直接进入 `CORNERED_BERSERK` |
| 清波账本 | 实际生成和死亡事件推进两波，检查已确认击杀与计划相等且无剩余活动记录 |
| 野外食草兽 | 无辜玩家靠近不索敌；遭受有效伤害后进入 `HERD_STAMPEDE` |
| 跨境界狼群 | 低阶狼认可更高境界同族头兽；跟随头兽的有效攻击目标而非仅选近玩家 |
| 动态豁免 | 已有本能瞬态移速的野兽，设置主人 UUID／施加待命效果后，下一个服务端刻不再运行战术且瞬态修饰消失 |
| 排除项 | 特效和未标记的六转玄息子不挂本能 Goal；另查带终局标记的玄息子构造旧追击时没有战术委托（未模拟打完整场终局） |

## 验证矩阵

| 版本 | 全量构建 | 验包 | 服务端行为 |
|---|---|---|---|
| 9.8 | 使用哈希匹配的正式本体；Java 21 编译全部 71 个正式源文件；10 套纯 Java 单测通过；20 个测试模组源文件另行编译打包 | `verify.ps1` 与其中的分档回归检查通过 | 未执行：独立服未得到 EULA 确认，不进入世界 |
| 10.4 | 使用哈希匹配的 10.4 内层本体；Java 21 编译全部 71 个正式源文件；10 套纯 Java 单测通过；20 个测试模组源文件另行编译打包 | `verify-104.ps1 -InnerOnly` 通过；默认严格模式按预期阻止缺少或不匹配的外层本体 | 未执行：没有精确 10.4 外层；未签署 EULA。不能将 10.20 外层与 10.4 等同 |
| 11.22 | 尝试构建；缺少脚本锁定的 11.22 内层本体，未生成 JAR | 尝试严格校验；缺少精确外层和内层。没有使用其它版本替代 | 未执行 |

- 9.8 与 10.4 各有 7 个 **独立 JVM 的真实 Minecraft 路径对象断言**通过。它们检测收拢方向、护卫点、40 格几何裁剪、实际路径节点和 96 格锚点。未启动 Minecraft 服务端，也没有用几何结果替代运行时夹具。
- 新验包脚本检查 Java 21 class 版本、真实本体注册表、变体标记、JSON/TOML 等文本的 UTF-8 编码及 BOM，并防止 11.22 专用 Mixin 串到其他变体。9.8 有旧版未注册的占位 class；10.4 不注册也不打包这四个 class。验包的负例使用临时复制件，包括注入 UTF-8 BOM 到 JSON/TOML、错误本体哈希和跨变体 Mixin，全部按预期拒绝；最终验包正反例合计 12/12 符合预期。9.8 和 10.4 原有整合打包入口另行验证了五个依赖的字节并保留附属 JAR 原条目；本交付只附独立包。
- 云端 PowerShell 通过临时路径兼容层复用仓库构建入口；不在交付补丁中修改 Windows 构建路径。没有发布任何原版／本体／依赖 JAR。
- **没有宣称实机零回归**：离线规则、实际依赖编译和验包通过；旧服务端战斗回归和新增 `hundredtest instinct` 未执行。预启动识别到模组不计为行为通过。文档中的 10.4 系列性格联动依据是已核对的可选接口和纯规则，不代表精确 10.4 外层的 RTS／NPC 接入已实跑。

## 复核命令

```powershell
powershell -ExecutionPolicy Bypass -File tools/build.ps1 -Variant 98
powershell -ExecutionPolicy Bypass -File tools/verify.ps1
powershell -ExecutionPolicy Bypass -File tools/build.ps1 -Variant 104
powershell -ExecutionPolicy Bypass -File tools/verify-104.ps1 -InnerOnly
```

拿到精确 10.4 外层后，用 `tools/prepare-104.ps1 -JarPath <原始10.4外层JAR>`，再执行不带 `-InnerOnly` 的严格 `tools/verify-104.ps1`。11.22 对应 `tools/prepare-1122.ps1`、`tools/build.ps1 -Variant 1122`、`tools/verify-1122.ps1`，未拿到匹配输入前不要跳过哈希检查。

## 安装与试跑

1. 源码补丁只能在前两切片已经应用的仓库上使用。先执行 `git apply --check malice-beast-instinct-slice3.patch`，再执行 `git apply malice-beast-instinct-slice3.patch`。没有推送 GitHub。
2. 测试服中放入对应版本的正式 JAR 和同一版本的 `testmods/` 夹具 JAR；每种各一个，不混装 9.8 和 10.4。正式服不放测试模组，不在正式存档运行本命令。
3. 使用已完成 Minecraft EULA 确认的空白独立服务端，JVM 添加 `-Dhundred.testInstinct=true`，启动后控制台执行 `hundredtest instinct`。若使用仓库的 Windows 驱动，把隔离服务端放在 `build/runtime-instinct-test`，执行 `node tools/server-harness.cjs --instinct --auto-stop`。
4. 只在日志出现 `HUNDRED_INSTINCT SUMMARY PASS` 后记为该变体本轮运行时通过。失败时保留 `HUNDRED_INSTINCT SUMMARY FAIL` 附近的完整堆栈和此前分项日志。该夹具不替代真人联机、客户端表现、多地形和长时平衡测试。
