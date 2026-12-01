# 蛊界100天

蛊界100天把蛊真人本体的妖兽接入 L2Hostility（恶意）难度系统，并加入百天挑战、分阶段兽潮和终局首领。仓库同时维护不同本体版本的适配包。

- **妖兽难度**按普通、精英和妖王管理词条，并提供四档难度。
- **百天挑战**包含波次、成长与奖励结算，兽潮配置和测试范围见下方版本说明。
- **野兽本能**涵盖野外群体行为、受伤退避和高阶狂暴。

面向 Minecraft 1.21.1、NeoForge 与 Java 21。安装时需要蛊真人本体及 L2Hostility，并选择与本体匹配的一个适配包。

[百天模式说明](docs/hundred-mode.md) · [验证记录](docs/hundred-validation.md) · [1.9.1 变更](docs/1.9.1-审查修复.md)

## 1.9.1 宗门更新适配

《大爱仙尊-（宗门更新）》使用 `build/libs/蛊界100天-1.9.1-宗门更新.jar`。将对应本体和适配包放入客户端及服务端的 `mods`，保留原有恶意及其前置。每端只放一份蛊界100天适配包。运行环境为 Minecraft 1.21.1、NeoForge 21.1.259 和 Java 21。

百天兽潮的测试候选池默认关闭。在独立测试世界体验兽潮时，可将服务端 `config/guzhenren_malice-common.toml` 的 `hundred.allowUnvalidatedPoolInTestWorld` 设为 `true`。

构建时依次执行 `tools/prepare-1122.ps1 -Variant sect`、`tools/build.ps1 -Variant sect`、`tools/verify-1122.ps1 -Variant sect`。本体在其他位置时，可在准备命令中用 `-JarPath` 指定。

## 1.9.0：野兽本能接入

接入用户提供的完整BeastInstinct补丁，保留9.8、10.4、11.22适配及终局六转玄息子。新增野外群体行为、受伤退避、兽潮有限回撤与高阶狂暴，修复11.22原生逃跑冲突。挑战存档升级到schema7并保留旧进度。

构建仍用`tools/build.ps1 -Variant 98|104|1122`，只安装对应本体的一份成品。配置、保存规则及本地验证边界见[1.9.0接入记录](docs/1.9.0-野兽本能接入.md)。

## 1.8.0：11.22 / 10.4 双版本

产品名为**蛊界100天**；`modId`仍保持`guzhenren_malice`，避免旧存档、配置和指令失效。命名规则见[命名约定](docs/蛊界100天-命名约定.md)。
基于当前1.7.1源码适配用户提供的11.22与10.4本体，保留百天兽潮、五境混编、六转玄息子、饰品禁用、奖励及等级权限规则。
说明与验证范围见[11.22适配说明](docs/1.8.0-11.22适配.md)与[10.4适配说明](docs/1.8.0-10.4适配.md)。新命名成品为`build/libs/蛊界100天-1.8.0-11.22.jar`和`build/libs/蛊界100天-1.8.0-10.4.jar`；按本体选择，旧9.8产物保留，不要混装。旧命名`guzhenren_malice-1.8.0-mc1122.jar`是已验收历史包，继续保留。

构建：11.22用`tools/prepare-1122.ps1` → `tools/build.ps1 -Variant 1122` → `tools/verify-1122.ps1`；10.4用`tools/prepare-104.ps1` → `tools/build.ps1 -Variant 104` → `tools/verify-104.ps1`。仍使用Minecraft1.21.1、NeoForge21.1.259、L2Hostility3.0.18与Java21。

单包整合版：10.4再执行`tools/package-bundled.ps1 -Variant 104`，得到`build/libs/蛊界100天-1.8.0-10.4-整合.jar`，内含恶意及其前置（L2Hostility/L2Library/L2Complements/Curios/Patchouli），mods里只需再放10.4本体；不要再放单独的恶意前置。详见[10.4适配说明](docs/1.8.0-10.4适配.md)。

模式及安全候选池的开关保持当前源码设置；首次使用需要检查服务端`config/guzhenren_malice-common.toml`中的`hundred.allowUnvalidatedPoolInTestWorld`。旧暂停/关闭/完成状态不会被升级重置。

## 百天兽潮 1.4.2（9.8专用测试交付）

1.4.2新增原生玩家恶意基础等级入口：`/guzhenren_malice level`查询，带数值设置；专用服OP2可修改，单人房主无需作弊，普通LAN访客只读。四档难度、聊天按钮和补全同步限制，详见[等级管理](docs/level-management.md)。

1.4.1禁用恶意自身30种Curios饰品，保留旧物品数据、其他模组饰品和普通材料/工具，详见[禁用说明](docs/disabled-accessories.md)。掉落护符一并禁用，原材料门槛仍由服务器的恶意配置决定。

1.4.0接入真实六转玄息子：终局兽群后单只登场，确认击杀后才完成；原生六蛊/反击/两种杀招配合模式建筑、剧情与掉落隔离。详见[接入说明](docs/xuanxizi6-integration.md)。

按用户要求，首次建立挑战数据时默认开启百天模式及现有候选池；管理员可以stop，已有关闭/暂停/完成状态不会被重启覆盖。
包含独立计时存档、阶段成长、管理员指令、分组围攻、两波/终局、Boss条及本模式实体清理。候选池的长期/真人多人实战验收仍未完成，默认开启不代表安全认证通过。

1.3.1兽潮使用混合五境编队：高阶少量登场并随天数逐步增加，不再整波替换成最高境界。默认第76天单人两波合计普通1、百8、千4、万2、兽皇1；第99天兽皇增至2只。高阶池使用9.8原生岩戌犬、垚犽犬、岳獒岩犬、山脉地岩犬，不用改名或只加恶意等级冒充境界。只对本模式标记实体屏蔽原生拆块调用，五境基础恶意预算/词条数量上限可分别配置。

1.3.2将用户提供的10.20索引与实际9.8逐项比对，第一批扩充普通池的土狼、豹；保留混合配额，高阶池未扩大。原生五境和旧恶意普通/精英/Boss标签各自保留含义，豹在兽潮中按实际普通境界使用私人L2配置。索引及完整字节码核对证据见交付包evidence/index98-audit。

1.3.3按用户指定《本体野兽1-5转划分》固化91只真兽完整分档：21/17/17/19/17只；排除灵狐黑洞、铁冠鹰虚影。生成时检查本体转数与编队槽位一致，实际已验证兽潮池仍为13种，不将尚未安全验收的类型自动放行。原始分类参考保存在docs/reference，verify.ps1会逐条核对文档、代码和真实9.8注册ID。

配置与管理：[docs/hundred-mode.md](docs/hundred-mode.md)；验证分层：[docs/hundred-validation.md](docs/hundred-validation.md)。
1.3.4以NeoForge21.1.259实际依赖编译，最低版本声明修正为21.1.259。远程服务器开启排查见[docs/hundred-server-259.md](docs/hundred-server-259.md)，特别注意服务端旧配置false与OP权限，不把客户端配置当成服务器配置。
新构建入口：`tools/build.ps1`（默认NeoForge21.1.259；Java21完整工具位于`build/tools`），成品：`build/libs/guzhenren_malice-1.4.2-mc98.jar`。
下方旧Python构建说明保留供历史版本参考；新版本使用冻结9.8依赖，禁止混入10.x内嵌本体。

蛊真人 × 莱特兰恶意（l2hostility）的适配附属 —— MC 1.21.1 / NeoForge 21.1.259+。

- 三档妖兽配置（普通 / 精英 / 妖王）：等级下限、血量攻击倍率、词条白名单
- 四档玩家可切换难度（安逸 / 标准 / 凶险 / 噩梦），存在存档里
- 剧情 NPC / 商人 / 术法特效被挡在恶意之外
- **自然妖兽不改本体基础属性；模式玄息子采用经核对的原生初始化分支**

详细说明：[docs/适配说明.md](docs/适配说明.md) ｜ 可视化版：[docs/适配说明.html](docs/适配说明.html)

## 构建（不走 Gradle）

```powershell
cd D:\daima\mcmod\蛊真人恶意
$env:PYTHONIOENCODING='utf-8'
python _build\javac_check.py   # javac exit: 0
python _build\pack_jar.py      # build/libs/guzhenren_malice-1.0.1.jar
python _build\verify_jar.py    # ALL OK
python _build\audit_ids.py     # 问题 0
python _build\check_bom.py     # BOM 文件数: 0
```

## 目录

| 路径 | 作用 |
|---|---|
| `src/main/java/net/guzhenren/malice/` | 6 个类：入口、标签、难度枚举、存档状态、事件钩子、命令 |
| `src/main/resources/data/guzhenren/tags/entity_type/` | 三档怪物标签 + 排除标签 |
| `src/main/resources/data/guzhenren/l2hostility_config/entity/guzhenren_malice.json` | 恶意的实体配置（三档） |
| `src/main/resources/data/l2hostility/tags/entity_type/whitelist.json` | **关键**：让恶意愿意接管本体妖兽（91 只） |
| `_build/` | 离线构建与审计脚本 |
| `docs/` | 说明文档（md + html） |

