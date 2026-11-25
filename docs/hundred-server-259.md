# NeoForge 21.1.259 服务端开启百天模式

使用`guzhenren_malice-1.4.2-mc98.jar`。目标MC1.21.1、Java21、NeoForge21.1.259、蛊真人9.8、L2Hostility3.0.18。此前1.3.3的元数据要求NeoForge至少21.1.263，不适合直接放到21.1.259服务器。

## 替换与配置

1. 正常停服保存。只替换旧恶意适配JAR，mods目录中保留一个新版本；客户端也同步新版本。不要删除世界、level.dat或本模式SavedData。
2. 在**服务端**`config/guzhenren_malice-common.toml`的`[hundred]`下核对以下两项。只改这两个值，保留其他平衡参数，不要用片段覆盖整份配置：

```toml
enabledByDefault = true
allowUnvalidatedPoolInTestWorld = true
```

3. 完整重启服务器，不能用/reload代替重载模组。候选池仍未完成长期/真人多人战斗认证；打开配置不代表这些验收已经通过。

新配置默认两项为true，但旧配置中的false被视为管理员设置并保留。更新JAR不会偷偷覆盖它。尤其allowUnvalidatedPoolInTestWorld=false会阻止自动开启、start、resume和retry。

## 查询状态并开启

游戏内先执行：

```text
/guzhenren_malice hundred status
```

- RUNNING：已经开启，不必再次start；“候选池尚未实战认证”文字不是关闭状态。
- OFF：管理员执行`/guzhenren_malice hundred start`，从第1天开始新挑战。
- PAUSED：管理员执行`/guzhenren_malice hundred resume`，保留进度继续。
- WAIT_RETRY：终局失败/中断，管理员执行`/guzhenren_malice hundred retry`。
- COMPLETE：已经完成，不再自动发动兽潮；不要为了开启而随意stop/start重置已完成挑战。

除status外操作要求OP权限2。控制台执行同名指令时去掉开头斜杠。提示“挑战未关闭，不能覆盖现有挑战”时先看status，不要盲目stop/start丢失原挑战进度。

## 已开启但暂时没有兽潮

百天模式使用独立有效游戏刻，不按睡觉跳过后的世界日期算。需要生存或冒险玩家在线，服务器正常推进；全员创造/旁观、无人在线或服务器暂停时不累计。

默认首次兽潮在累计5个有效游戏日后，即模式第6天开始处进入60秒预告。20TPS时约需100分钟有效在线时间；低TPS会更久。普通空闲阶段没有常驻Boss血条，也没有单独的“百天界面”，以status中的有效刻是否增加判断。

## 仍然失败时需要的证据

请提供服务端实际加载的恶意适配版本、`hundred status`与开启命令的完整提示，以及服务端`logs/latest.log`中模组加载/错误片段。客户端版本和客户端配置不能代替服务端信息。

1.4.0已接入六转玄息子，终局兽群后单只登场；详情见xuanxizi6-integration.md。
