# 百天兽潮开发断点（用户要求先保存）

> 历史断点：用户随后要求继续。取消入世补挂已修复，当前39项主流程、5项重启、15项生命周期矩阵、9项64只压力样本通过；最新证据及剩余真人验收以 hundred-validation.md 为准。下文保留保存时的原始状态，不作为当前未修复清单。

## 当前状态

源码保留于当前工作区，版本1.2.0，目标9.8。当前JAR为开发测试包，生产安全门禁默认关闭，未安装到游戏目录。用户在本轮要求“先保存”，本断点不表示所有开发和验收已完成。

已有：独立有效刻时钟/SavedData、六阶段成长、管理员命令、玩家分组与公平记录、预告/两波/终局/重试、限量分批生成、安全点与追击、模式UUID清理、Boss条、9.8死亡掉落隔离Mixin、独立构建/验证及服务端/客户端测试工具。

## 验证证据

- 3套纯Java逻辑测试通过；Java21全量23个生产源码编译通过；当前JAR30个class，mc98资源ID检查通过。
- 真实服务端主流程先后通过32/36项；下一刻补挂修复后通过37项（含addFreshEntity之后认主的回归）。
- 前一候选包的实际停服重启5项通过；保存/停止、所有维度保存和退出0已有记录。
- 真实客户端进入overworld、公告与Boss条、200客户端刻、截图和退出0已验证。Pehkui缺失引发的本体玩家刻崩溃已通过补齐独立测试依赖解决。
- 64只真实候选怪10秒AI围攻样本9项通过；七种候选均出现，65只请求被拒，墙/箱子NBT未变，取消后无关掉落保留；平均7.310219ms、P95 8.9668ms、最大38.5286ms。该基准来自延迟补挂修复之前的候选包，不等同于最终包完整性能认证。

## 明确未完成项：恢复时从这里继续

1. **已复现、尚未修复：取消加入事件的补挂边界。** MaliceEvents NORMAL onJoin先排队，其他LOWEST监听器随后取消加入；该实体没有removed标记，下一刻仍会被补挂。新回归已加入src/testmod的HundredRuntimeTests，失败标签为 `canceled join never receives fallback initialization`。下一步应在ensureAttached访问区块/初始化前验证实体确实已加入当前ServerLevel（例如UUID查询返回同一对象），然后运行真实回归。不要把现有37项通过当成新增用例也通过。
2. 当前最后一次改动是MaliceEvents补挂改为下一服务器刻队列；已验证脚本后认主保护，仍需完成上项取消入场保护。
3. **待核查而非已确认缺陷：** L2运行期成长/复制机制是否可能绕过“初始化最终等级300上限”。需继续读实际3.0.18相关类后决定，不凭猜测添加接口或全局Mixin。
4. 真人多客户端聚集/分散、完整死亡复活/离场/断线战斗矩阵、长时间建筑/容器/地形验收和完整整合包压测未完成；生产池尚未正式放行。
5. 修复后重新编译、跑完整当前服务端回归、重启检查和最终JAR客户端复验；更新验证记录与最终哈希。

## 路径和复现

- 构建：tools/build.ps1；只测逻辑加 -TestsOnly；资源/JAR：tools/verify.ps1。
- 实际JAR被冻结在build/inputs；依赖哈希build/dependency-lock.json；完整JDK21在build/tools。禁止直接用游戏目录目前的10.20代替9.8。
- 服务端：build/runtime-test；命令管道commands.txt；日志console.log与logs/latest.log。
- 测试模组：tools/build-testmod.ps1；`node tools/server-harness.cjs --suite`。带 --auto-stop 时仅成功SUMMARY后正常save-all/stop；失败后需通过commands.txt明确停止。
- 客户端：tools/build-testclient.ps1、tools/launch-client.cjs；build/runtime-client，截图screenshots/hundred-client.png。
- 测试世界是独立目录，测试准备阶段明确强制加载区块；生产生成代码不强制加载区块。
- 未写入用户存档、未安装模组、未修改系统Java，未推送或提交Git；源码与本断点ZIP是当前保存结果。
