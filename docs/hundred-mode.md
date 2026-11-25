# 蛊界百天兽潮（9.8专用）

## 版本与当前交付边界

MC1.21.1 / NeoForge21.1.259（1.4.0编译与服务端验证目标） / 蛊真人9.8 / L2Hostility3.0.18。此前1.3.3包最低声明21.1.263；21.1.259服务器请用1.4.0及[服务端开启说明](hundred-server-259.md)。
L2Library3.0.10、L2Core3.0.9+1为本地编译/独立服务端验证组合。不要混装多版L2Library或同时装多个恶意适配包。
实际玩家运行还需要Pehkui3.8.3+1.21-neoforge；9.8元数据虽声明可选，但缺失时玩家刻更新会崩溃。验证目录另含GeckoLib4.7.7、PlayerAnimator2.0.4、Curios9.5.1、L2Complements3.1.3、Patchouli93。

1.2.1起默认开启：新世界或尚无本模式数据的旧世界，首次启动即从第1天运行，无需输入start。1.5.0起`allowUnvalidatedPoolInTestWorld`默认改为false：新建配置的服务器升级后不会自动开出百天模式，需管理员显式设为true再`start`；旧配置里的原值保留，不替管理员改设置。已有挑战的OFF/PAUSED/WAIT_RETRY/COMPLETE状态及进度保持原样，不因升级或重启自动覆盖。
候选池长期/真人多人实战验收仍未完成，改变默认值不代表认证通过。旧版已生成配置中的false仍作为管理员明确禁用保留。已有OFF挑战需要管理员start，不会自行重开。

1.4.0新增独立六转玄息子终局阶段：两波兽群及额外兽皇清完后只生成一只，击杀才完成。默认18只妖兽后加1只玄息子，详情见[xuanxizi6-integration.md](xuanxizi6-integration.md)。该NPC不进入五档妖兽目录，原分类和增长配额保留。

1.5.0把境界从"只有等级差"改为"等级 + 属性 + 机制"三件套，并为每只妖兽定义战斗类型。**等级本身在大后期会被`levelCap=300`压平**（噩梦难度第76天后千/万/皇三档的等级预算分别是352/440/528，全部撞上限），因此五境差异主要由本节的属性与机制提供，不能再靠等级拉开。属性通过独立`AttributeModifier`施加，不改L2的血量/攻击倍率，避免与L2等级加成双乘。境界机制在妖兽自身AI刻内计时触发，不做全服实体扫描：百兽王每20刻给12格内普通妖兽加速；千兽王命中附加中毒；万兽王每120刻震地（3格击退+缓慢）；兽皇每100刻8格虚弱光环、每400刻召唤2只普通妖兽（默认30秒后消失，不计入击杀账本）、血量低于50%一次性狂暴加速。召唤物带独立标记，死亡不推进`killed`，因此不会把普通围攻判成"实体记录不完整"。

## 管理命令

- `/guzhenren_malice hundred status`：所有人可查询状态、天数、有效刻、阶段、波次、击败数、当前/全服预留及最近结果。
- `... start`：权限2；仅OFF状态开启全新挑战，原存档从第1天开始。
- `... pause`：权限2；冻结时间，中断当前围攻，无完成奖励。
- `... resume`：权限2；恢复计时，不补刷被中断普通围攻；终局中断进入第100天等待重试。
- `... stop`：权限2；关闭模式，清理本模式实体，新初始化自然妖兽恢复原难度。已有怪不追溯修改。
- `... retry`：权限2；仅失败/中断终局可用，重新预告并开始终局。
- `... setday <1..100>`：权限2；调试运行或暂停的挑战，中断当前围攻，不补历史事件，不覆盖COMPLETE状态。

## 计时与阶段

1.3.3的本体转数按用户指定《本体野兽1-5转划分》：普通21、百兽王17、千兽王17、万兽王19、兽皇17，共91只。完整映射保存在HundredRealms，与实际9.8注册ID逐条核对；不按血量/攻击判转。huli_0/huli_1均为1转，无后缀hunshou为5转，虎族最低2转，彪与金刃王虎均4转，地牢雷冠头狼为4转；ling_hu_hei_dong及tieguanyingxuying不作为真兽。该完整目录不等于安全准入池，下表只列实际可刷的32种（1.5.0由13种扩到32种），生成时须与目录转数一致。旧恶意三档标签继续用于原有适配，不能作为本体转数替代。

有生存/冒险玩家在线，服务器未暂停且正常推进时每刻加1；24000刻一天，开启为第1天。睡觉与`time set/add`不影响独立时钟。无人暂停，重登、正常保存重启不清零。普通围攻每累计120000有效刻触发，因此首次触发在第6天开始处；第100天开始触发终局，替代普通调度。

1–10/11–30/31–50/51–75/76–99/100天对应六阶段。倍率初始0.6/0.9/1.2/1.6/2/2，属于初始平衡值，不是原著设定。
结算为`round(L2原始等级 × 难度倍率 × 初次初始化阶段倍率)`，最多300并服从L2更低上限。实体保存初次阶段快照，跨天不改旧怪、不刷新词条或回血；明确的L2管理员reinit仍属于L2本身的重初始化行为。

1.6.0新增五阶段曲线（默认关闭）。与上面六段`stage`正交：`stage`仍决定L2等级倍率，五阶段只决定"配额怎么分给五境"和"兽潮间隔多少天"。开启后（`phaseWeightsEnabled=true`）整次两波的编队由权重按最大余额法分配，平局给低境界、结果确定、按境界升序排列（先遇弱的）；`finalBossCount`个额外兽皇固定追加在末尾。默认权重（普通/百兽王/千兽王/万兽王/兽皇）与间隔：阶段1（1–20天）100/0/0/0/0、阶段2（21–40天）70/28/2/0/0、阶段3（41–60天）45/35/15/5/0、阶段4（61–80天）25/32/25/15/3、阶段5（81–100天）10/25/30/25/10；间隔6/5/5/4/3天。关闭时（默认）1.5.0的解锁/峰值曲线仍是唯一权威，两者不叠加。

1.3.1兽潮使用混合编队，下表为各天数最高解锁境界，高阶不会取代整波低阶：

| 挑战天数 | 最高解锁原生境界 | 当前通过检查的对应生成类型（1.5.0：共32种） |
|---|---|---|
| 1–10 | 普通妖兽 | `hui_lang` `tu_quan` `tu_lang` `dian_lang` `xiong` `hui_xiong` `hong_xiong` `dian_xiong` `bao` `shi_ying_she` |
| 11–30 | 百兽王 | `yan_xu_quan` `hu` `gangjiagui` `xunjiejinbao` `ke_wen_she` |
| 31–50 | 千兽王 | `yao_ya_quan` `lei_dian_lang` `lianchenlu` `shangjianxuangui` `su_hui_she` |
| 51–75 | 万兽王 | `yue_ao_yan_quan` `dilaoleiguantoulang` `lei_guan_tou_lang` `liaoyuanhuoxiong` `jinrenwanghu` `qiebaoxuanying` |
| 76–99、100终局 | 兽皇 | `shan_mai_di_yan_quan` `bumiexuanwu` `fengleidianlanghuang` `xiongshabaihu` `hhongtaofuhailing` `ji_feng_lve_yun_diao` |

犬系境界以9.8原生掉落材料与对应说明核定，不以拼音/名字长短猜测。岩戌犬掉落百兽王犬材料，垚犽犬掉落千兽王犬材料。1.4.x每个高阶只放入一条已核验犬系；1.5.0按同一份91只本体转数目录把池扩充到32种，新增条目均取自该目录且逐个核对存在于9.8注册表（名字沿用本体的注册ID，未新造实体、未改注册ID）。扩充后的池仍属"未经真人多人实战验收"的候选池，因此门禁默认关闭（见下文`allowUnvalidatedPoolInTestWorld`）。


1.3.2参考用户提供的10.20索引，但逐项重新核对实际9.8：仅新增普通土狼、豹。两者9.8初始化明确写入zhuanshu=1，加入本模式标记条件下的原生死亡尾部隔离。豹原有恶意精英标签保留，兽潮出生境界与旧恶意三档不是同一概念；新兽潮使用对应出生境界的私人L2预算和词条上限。其他新增高阶、飞行和水生类型尚未完成准入验证，不自动加入。

高阶数量按整次两波兽潮计算。百/千/万/皇在11/31/51/76天解锁，默认从2/1/1/1只逐步增长，到99天配额为10/6/3/2。优先保留高阶配额，低阶在剩余容量内分配，普通妖兽补足；人数增加不成倍增加兽皇。单人默认第76天16只为普通1、百8、千4、万2、皇1，第99天为百5、千6、万3、皇2。较高阶排在第二波后段。终局18只为上述99天编队加默认2只额外兽皇，合计4只兽皇。自定义极小波次会按容量从低阶开始截减，不突破总数。

增长按天数线性插值后四舍五入，例如默认兽皇第76–87天配额1只，第88–99天配额2只。预告时固定并保存本次编队，跨天、生成位置失败重试不会重算高阶配额；成功入世才推进槽位。重启仍将活动围攻记为中断，不补刷。此处数字是可配置初始平衡参数。

升级保留已有挑战时间；新一轮按当前天数使用新境界，旧实体不追溯替换。此变化仅决定本模式生成的兽潮实体，自然生成仍由本体负责并沿用阶段恶意成长。

等级倍率仍在L2词条抽取后应用，不增加词条数量。五境的基础预算默认20/55/80/100/120、安全词条数量上限默认1/2/2/3/3；这只是可配置的初始平衡参数。高阶使用真实本体实体与原生属性，不通过篡改基础实体属性制造境界。已有实体保存出生境界；跨天不会变形或重算境界，终局额外首领同样是原生兽皇。

## 配置

首次加载生成`config/guzhenren_malice-common.toml`，`[hundred]`下：

- `stage1Multiplier`至`stage6Multiplier`：阶段倍率。
- `enabledByDefault=true`：仅首次创建挑战数据时自动开启。设false可恢复手动start；不会覆盖已有挑战状态。
- `levelCap=300`：模式等级上限，不可超过300。
- `realm1BaseLevel`至`realm5BaseLevel`：五境L2基础预算，默认20/55/80/100/120，范围1–300。
- `realm1TraitCap`至`realm5TraitCap`：五境安全词条数量上限，默认1/2/2/3/3，范围1–3，不保证抽满。
- `hundredKingInitialCount/thousandKingInitialCount/tenThousandKingInitialCount/emperorInitialCount`：首次解锁时整次两波配额，默认2/1/1/1，范围0–48。
- 对应四个`...PeakCount`：到第99天的配额，默认10/6/3/2，范围0–48；低于InitialCount时按InitialCount处理。增长使用四舍五入，只有后续兽潮使用新配额，已有怪不升级变形。
- 旧`normal/elite/boss BaseLevel/TraitCap`六项保留兼容旧实体；1.3.0新兽潮使用上述五境配置。
- `intervalDays=5`、`warningSeconds=60`、`timeoutSeconds=900`。
- `basePerWave=8`、`extraPerPlayer=4`、`perWaveCap=24`。
- `globalAliveCap=64`、`spawnsPerSecond=2`。
- `leaveGraceSeconds=30`：全组离场/死亡期间宽限；死亡复活后可在宽限内返回。
- `finalBossCount=2`：终局第二波额外兽皇数量，不控制玄息子数量；玄息子固定后续单只。
- `allowUnvalidatedPoolInTestWorld`：**1.5.0起默认false**（1.2.1–1.4.2默认为true）。false会阻止自动与手动开启百天模式，并给出"候选池尚未完成客户端战斗/建筑验收"的提示。候选池至今仍未完成长期、真人多人、多地形实战验收，因此默认值改回关闭；**已生成的旧配置保留其原有取值**，升级不会替管理员改写，需要自行改成true才会开启。
- 1.5.0境界属性（全部为独立`AttributeModifier`，不影响L2血量/攻击倍率）：`realm1..5SpeedMul`=1.00/1.06/1.10/1.14/1.20；`realm1..5KnockbackResist`=0/0.25/0.50/0.70/0.90；`realm1..5Armor`=0/4/8/12/16；`realm1..5FollowRange`=32/40/48/56/64（只抬高不降低）。
- 1.5.0 `[hundred.mechanics]`：`realm1AuraRadius=12`、`realm1AuraSpeedBonus=0.08`、`realm2PoisonSeconds=4`、`realm2PoisonAmplifier=1`、`realm3QuakeInterval=120`、`realm3QuakeRadius=3`、`realm4AuraRadius=8`、`realm4AuraInterval=100`、`realm4SummonInterval=400`、`realm4SummonCount=2`、`summonLifetimeSeconds=30`、`realm4EnrageThreshold=0.5`。全部设为对应最小值或0可关闭单项机制。
- 1.6.0 `[hundred.phases]`：`phaseWeightsEnabled=false`（默认关闭，关闭时1.5.0曲线生效）；`phase1LastDay`至`phase4LastDay`=20/40/60/80；`phase1IntervalDays`至`phase5IntervalDays`=6/5/5/4/3；`phase1Weights`至`phase5Weights`为逗号分隔的五档权重（普通/百兽王/千兽王/万兽王/兽皇），格式错误、段数不对、含负数或全零时自动回落到该阶段内置默认值并在启动日志告警。
- `[hundred.rewards]`：新配置 `rewardsEnabled=true`，已生成配置保留其原值。每十天基础属性与最高流派道痕各 +10%，不再发寿元；旧 `rewardTier1..6` 清单停止使用。详见“每十天成长奖励”。
- 1.5.0 `[hundred.types]`：`beastTypeOverrides`（字符串列表，默认空），格式`实体ID=类型`，类型可写`STRENGTH/SPEED/POISON/FLIGHT/DEFENSE/GROUP/SPECIAL`或中文`力量/速度/毒素/飞行/防御/群体/特殊`；无法解析的行会在启动时汇总成一条WARN，不中断启动。
- 1.5.0 `globalMixinGate=true`：实体刻Mixin的快速返回开关。开启时，没有终局Boss/子实体标记的实体直接走原版`tick()`，不再进入本模组逻辑；仅用于排查问题时关闭。


建议停服后修改配置并重启。正在围攻时不要热改数量、上限或时间参数。调整倍率不会批量更新已有怪。

## 战斗类型（1.5.0）

七种类型定义在`BeastTypes`（纯Java，可离线单测；上线可用`/guzhenren_malice beasttype [实体]`查看实际归属），不新增实体、不改注册ID，只调整本模式生成的妖兽的属性与机制：

| 类型 | 池内成员（32只全部覆盖） | 移速 | 护甲 | 击退抗性 | 攻击 | 可用L2词条 |
|---|---|---|---|---|---|---|
| 力量 | `xiong` `hui_xiong` `hong_xiong` `dian_xiong` `hu` `yue_ao_yan_quan` `liaoyuanhuoxiong` `jinrenwanghu` `xiongshabaihu` | ×0.95 | +2 | 0.30 | ×1.15 | `tank` `counter_strike` |
| 速度 | `hui_lang` `tu_quan` `dian_lang` `tu_lang` `bao` `xunjiejinbao` `hhongtaofuhailing` | ×1.20 | 0 | 0.00 | ×1.00 | `speedy` `counter_strike` |
| 毒素 | `shi_ying_she` `ke_wen_she` `su_hui_she` | ×1.00 | 0 | 0.10 | ×0.95 | `regenerate` `tank` |
| 飞行 | `qiebaoxuanying` `ji_feng_lve_yun_diao` | ×1.15 | 0 | 0.00 | ×1.00 | `speedy` `regenerate` |
| 防御 | `yan_xu_quan` `gangjiagui` `yao_ya_quan` `shangjianxuangui` `shan_mai_di_yan_quan` `bumiexuanwu` | ×0.85 | +8 | 0.50 | ×0.95 | `tank` `regenerate` |
| 群体 | `dilaoleiguantoulang` | ×1.10 | +2 | 0.10 | ×1.00 | `speedy` `tank` `counter_strike` |
| 特殊 | `lei_dian_lang` `lianchenlu` `lei_guan_tou_lang` `fengleidianlanghuang` | ×1.00 | +4 | 0.15 | ×1.10 | `reprint` `killer_aura` |

类型只决定属性倾向与L2可抽词条，境界决定数值上限与机制。二者的乘积仍需服从`realm<N>BaseLevel`与`levelCap`。表中词条全部来自1.4.2数据里已出现的真实`l2hostility:`词条ID，没有新造词条。飞行类型只做属性与词条调整，**不改变本体原有移动方式**（不新增飞行AI）；这一限制是有意的，避免与本体未验证的抬升逻辑冲突。

## 每十天成长奖励（1.7.0 修订）

挑战计时自然到达第 **10、20、30……100 天**时结算，共十次，和兽潮胜利解耦。每位在线、存活的生存/冒险玩家，按自己的当前基础数值独立成长 **10%**，不按人数均分。暂停、离线停表期间不推进奖励。

- 基础攻击与基础生命：增长本体的 `gjl`、`smz` 计分板；本体属性重算仍会保留。整数计分板向下取整，小数部分保存在玩家持久数据中并参与下次复利，不会因低基础值而永久损失进度。例如基础攻击 7：第一次保存为 7 + 0.7，下次为 8 + 0.47。
- 精力上限、魂魄上限：增长本体对应上限字段，不直接填满当前资源；仍受本体其他正常成长、损失和重置规则影响。**真元上限不参与奖励，不作修改。**
- 道痕：在本体全部 **44 个流派**中寻找自身当前道痕最高的一项，仅该项增长 **10%**。包含本体两种字段拼写，排除总量缓存；并列时按字段名固定选择一个；全部为零时不会凭空产生道痕。
- **不再增加寿元**。境界、资质、体质、流派造诣、动态气运/念头不属于此次基础属性奖励范围。

按每次结算前的值计算复利，例如最高道痕 100 → 110 → 121；正常连续领取十次约为初值的 **2.5937 倍**。不会发物品、经验或临时药水效果。

新配置默认 `[hundred.rewards].rewardsEnabled=true`；已有配置保留原值，旧配置若为 false，需手动开启。旧 `rewardTier1..6` 固定数值/物品清单停止使用，也不再据其发寿元。

已结算天数写入世界存档（schema 6）。正常保存重启、终局 retry、管理员回调日期不会重复结算；新开挑战才重置。管理员跳天跳过已到达的里程碑，不补发；旧存档加载以当前天数为基线，不追补历史；当次关闭奖励、无人可领或玩家数据异常时也不在稍后补领。数值异常/溢出会在写入前跳过该玩家并记录告警，不影响其他玩家。正常保存的防重复记录不代表异常断电时世界与玩家文件具有跨文件事务保证。

验证：9 套离线规则测试、59 个主源码 Java21 全量编译通过；隔离 NeoForge 21.1.259 服务端通过 71 项奖励断言，覆盖全部 44 种道痕、并列选择、零道痕、多人独立成长、复利与整数小数进度、本体 NBT 和奖励里程碑往返、旧存档基线、本体重算、禁用开关、真元上限不变、无寿元和溢出保护。使用 FakePlayer 验证服务端路径，未替代真人客户端显示和长期平衡验收。

## 围攻与安全

同维度96格连通分组，每次围攻一组；按成员最近受袭序号取组的最近值，优先最久未受袭的组，重登不重置。参与成员及各自起点在预告时锁定，后加入者不临时增加数量。

普通两波，逐波击退：每波`min(24,8+4*(参与人数-1))`，按当前阶段生成对应的原生五境妖兽。终局第二波额外追加配置数量的原生兽皇，不再用熊改名冒充首领。旧的普通/精英/妖王标签继续服务自然妖兽恶意适配，不代表本模式五境界。

除原有七种普通候选外，仅新增上述四种原生犬王。它们的原生tick会调用`POHUAIFANGKUAIProcedure`；9.8专用强制Mixin只对带本模式标记的施术者取消该拆块入口。无标记自然妖兽与宠物仍走原本行为，不能将此保护理解为全世界关闭本体拆墙。已核查选定犬系及其有限时特效调用链；其他高阶不自动纳入。1.4.x 全局只允许speedy/tank/regenerate三种L2词条；**1.5.0 起改为按实体所属战斗类型放行各自的词条集**（见"战斗类型"表），仍只从1.4.2已出现的真实词条里选，初始化前使用私有配置，其余词条全部拉黑；没有把`presetTraitsOnly`当白名单。

兽皇池 6 只（山脉地岩犬、凶煞白虎、不灭玄武、风雷电狼皇、洪涛覆海灵、疾风掠云雕）在兽潮中都不再显示本体单体Boss血条，只保留本模式总进度条；这 6 只在 9.8 里各自声明了 `bossInfo`，因此按类逐个拦截（1.5.0 起共 6 个血条 Mixin）。无兽潮标记的自然同类仍显示原生血条。实体名称保留出生境界与原生物种，不随跨天改名或变形。

在目标32–64格内寻找已加载且实体运行的区块；检查完整碰撞箱、落脚、头部空间、液体、容器和天空开放。封闭或屋顶覆盖区域不生成。开放院落可能生成；本实现不尝试识别玩家所有建筑边界。无法找到安全点时不刷，最终超时失败。封闭建筑中的玩家可能只能被围堵，怪物不拆墙。

全服模式实体额度包括卸载后尚未确认死亡/清理的UUID。取消只discard有独立模式标记和登记记录的实体；卸载实体下次进场时清理，不强制加载区块。未知移除/卸载不算击杀，不能误判胜利。

本模式实体不产生物品和经验掉落，正常自然生物掉落不变。9.8专用Mixin隔离本体死亡过程直接创建的掉落及魂魄；不扫描删除附近物品，保留玩家掉落物。

1.7.1 起改为绑定**实际死亡来源**：只在标记妖兽自身的受伤/死亡调用内捕获掉落来源，并向其原生 `queueServerWork` 延迟任务传递世界实例、实体 UUID 和死亡坐标。`ServerLevel.addFreshEntity` 仅拦截该来源所在世界、死亡点 3 格内的物品和经验球；无关任务不因附近或最近发生过死亡而被包装，其他维度同坐标不受影响。嵌套调用与异常退出均恢复原作用域，玩家投掷物继续放行。候选池中保留死亡尾部的 19 种原生类另包装完整 `die()`，覆盖绕过 `hurt()` 的直接死亡入口；其余 13 类保留原先的尾部取消。回归命令：`hundredtest serverdropaudit` 检查来源/维度/异常/真实队列和标签告警，`hundredtest realmdrop`、`hundredtest directdrop` 分别检查 32 只候选怪的受伤死亡、直接死亡及其延迟 100 刻掉落。

终局全清才COMPLETE，停止自动围攻，自然新怪保留第100天强度。终局失败或重启中断停第100天，由管理员retry。玩家死亡正常复活，不改服务器死亡规则。

## 存档和测试

独立数据为`<world>/data/guzhenren_malice_hundred.dat`，原难度文件保持独立。正常保存/重启保留有效刻、状态、目标/围攻及实体记录；重启时当前围攻视为中断，绝不整波重刷。和其他SavedData一样，异常断电可能回退到上次落盘；不承诺跨世界/区块事务的崩溃原子性。
1.6.0把存档schema从4升到5：`totalPlanned`/`killed`只记妖兽（含终局额外兽皇），玄息子单独记在`bossPlanned`/`bossKilled`，因此"击败妖兽"再也不能替代首领判定。旧存档（schema 4）读取时两个新字段归零——正常启动本来就会取消进行中的围攻，不存在需要迁移的账本；其余字段语义不变，旧存档可直接加载。

构建：`tools/build.ps1`；逻辑测试：`tools/build.ps1 -TestsOnly`；JAR验证：`tools/verify.ps1`。构建工具及冻结依赖位于项目build目录，未写入游戏目录。
完整JDK缺失时可执行`node tools/setup-jdk.cjs`，固定下载已校验的Microsoft JDK21.0.13，仅解压到项目目录。构建脚本中的MC库路径和启动profile为本机环境；迁移机器时需调整`tools/build.ps1`中的路径，保留9.8/L2哈希校验。打包所需9.8实体表在`tools/entities-9.8.txt`，不再依赖被Git忽略的旧`_build/variants`目录。
独立测试模组源码在`src/testmod`，`tools/build-testmod.ps1`只打到测试服务端。它使用假玩家检查服务端路径，不能替代真实客户端进入、多人战斗和建筑验收。

服务端自动复现入口：`node tools/server-harness.cjs --suite --auto-stop`、`--restart --auto-stop`、`--matrix --auto-stop`、`--stress --auto-stop`、`--soak --auto-stop`、`--phases --auto-stop`（1.6.0 五阶段曲线，跑完自动复原配置）、`--spawndiag --auto-stop`（1.6.0 生成失败聚合诊断，临时改上限后复原）、`--rewards --auto-stop`（1.7.0 每十天百分比成长，临时开奖励后复原）。restart必须接在suite成功正常停服后执行；matrix/stress/soak会使用并清理独立测试夹具。客户端复验使用`tools/build-testclient.ps1`及`node tools/launch-client.cjs`，只写`build/runtime-client`。`tools/create-delivery.ps1`将当前源码、JAR、说明和验证证据保存为带时间戳的交付目录与ZIP，不执行安装或发布。

详细结果与剩余验收见[hundred-validation.md](hundred-validation.md)。

扩展自动验收：`--soak --auto-stop`运行1200服务器刻围攻，并通过仅测试模组的移除调用栈跟踪区分死亡、合并和模式清理。`--combat --auto-stop`使用独立`build/runtime-combat-test`服务端；客户端运行`node tools/launch-client.cjs --combat`。加入`--multiplayer`时，还需运行第二个真实客户端`node tools/launch-client.cjs --combat --buddy`。测试会给测试角色装备、临时调整测试世界波次数量、日光与生物生成规则，并自动攻击/复活/退出；这些夹具不包含在游戏JAR中，不等同于真人操作或完整默认规模的实战验收。

