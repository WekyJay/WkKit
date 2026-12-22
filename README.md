# JiuJiuTool：WkKit集成测试线

版本：1.1.1-compensation-test1。目标：Java 25 / Folia、Shiroha 26.2 API build 7。仅供本机测试；礼包原有GUI沿用原版，补偿NPC使用JiuJiuMenu铜边对白。

本次新增：礼包可选 `ClaimUntil`（含时区的ISO时间，到达即停止领取，空值不限）和 `AuditIP`（默认false）。开启审计的单次礼包以UUID补充核对已领状态，改名不能重复领取；领取请求记录IP供人工核查，不自动按IP拒绝或处罚。未决attempt/review也按已占用处理，避免崩溃后改名绕过；人工核对前不得清理或自动补发。已初始化数据库的服务器不会重新导入YAML；本次本地测试服已停服单独注册Maintenance20261208定义，不交付整库。

## 来源与范围

以 WekyJay/WkKit master / v1.5.0（33985fbec0228152d09fb19d5be50c60ca8c36a4）为礼包源码基线，在 JiuJiumc/WkKit 的 integration/jiujiutool-kits-test-20261205 分支维护。WkKit实际LICENSE为Apache-2.0，保留LICENSE/NOTICE。

合并D:/Github内已核对的JiuJiuTool 1.0.1完整源码（hat、suicide），没有找到可核实的该插件GitHub上游，不能声称其远端最新已核对。本工程是修改后的维护源码，非作者原版；包含完整集成业务源码、资源、测试、构建脚本和必要API编译输入。没有其他插件完整工程或成品。

## 构建

安装JDK25并联网：Windows `gradlew.bat clean build`；Linux/macOS `bash gradlew clean build`。Gradle Wrapper 9.7.1。输出 `build/libs/JiuJiuTool.jar`。不要安装名为WkKit的第二份插件。

`libraries/VaultAPI-1.7.1.jar`仅作为Vault公开接口编译依赖，不会打入成品，也不是要安装的Vault插件。MythicMobs签名源码在libraries/mythic-api-signatures，仅编译主源码，不打入成品；运行时须使用真实MythicMobs5公开API。可选依赖为Vault及经济服务、PlaceholderAPI、MythicMobs，对应功能须实际配置。

`libraries/PlugManX-3.2.1.jar`为未经修改的MIT许可编译输入，SHA256 660a48c5975ab1eae67a9273e8eb0fdb607f34d7644730e51041d3f8bdfedcf2；compileOnly，不打入成品。运行时使用服务器已有PlugManX，不新增第二个插件JAR。

NBT-API 2.16.1的58份Java源码在libraries/nbt-source，遵守该目录MIT许可。原始Maven sources输入SHA256：F496FDCBCFE93B015B8DA6D9C37A7B3BEA0F51B0FB2EF336EF671567290A8D86。只在源码层更换包名并去除遥测/联网更新任务，经javac编译，不修改、注入或重定位输入字节码。其他运行库由Gradle正常解析并打包。

## 功能与配置

保留/hat、/suicide；礼包命令/kit（别名/wkkit、/wk、/kits、/礼包），支持创建/编辑/预览/菜单领取、邮箱、在线及离线补偿、全服/在线/分组批量发放、实体礼包、怪物掉落、次数/权限/延迟/Cron、首次等待、物品/命令/Vault金币/MythicMobs、CDK生成/查询/核销/导出、PAPI、日志与SQLite/MySQL存储。

根config.yml沿用原工具设置；礼包配置、Menus、Language在plugins/JiuJiuTool/kits。默认SQLite；已移除新人自动发放，旧NewComer配置不再读取。第一次启动将礼包YAML、玩家、邮箱与CDK兼容数据导入数据库；数据库随后是礼包定义与领取数据的权威来源。修改已有定义请用/kit edit，删除用/kit delete；单改已导入Kits/*.yml不会覆盖数据库。/kit reload重载菜单与语言，连接参数变更需完整重启。没有自动读取另一插件WkKit目录；既有独立服数据需停服核对后显式迁入，不覆盖未知数据。

/kit send <礼包ID> <玩家|@All|@Online|@Me> [1..10000] 发邮箱；@All为身份索引中已进服的玩家，@Online为当时在线快照；单次输入的礼包数量上限10000，每人每种邮箱最多60000。
/kit give <礼包ID> <玩家|@Me> [1|2|3|4]：1物品内容，2物品+命令，3实体礼包，4物品+MM；离线或相应空间不足时按兼容规则入邮箱，2空间不足直接拒绝。
/kit cdk create <1..1000> <礼包ID,礼包ID> <批次>；verify <码>；exchange <码>；export <批次>。兑换事务将全部礼包入邮箱，需/kit mail领取实体后右键拆包。
/kit pending检查未决凭据；/kit resolve <玩家> <精确凭据UUID> confirmed仅在人工核对背包、金币、命令实际结果后解除锁，不补发。
/kit diagnostics deep检查物品与标签、编辑页构建和次数初始化，不代表真人GUI验收。

## PlugMan热重载

已针对PlugManX3.2.1与Shiroha/Folia26.2实现单插件热重载。游戏内 `/plugman reload JiuJiuTool`，控制台 `plugman reload JiuJiuTool`；支持plm及实际注册的命名空间别名。unload、disable、restart走同样的异步收尾，load/enable由PlugMan负责。普通玩家仍受PlugMan原权限控制。

先暂停新礼包业务，等待已接收的领取与外部命令结果落盘，取消编辑输入/分页请求，再在每个玩家的实体线程关闭本插件页面；不关闭无关插件菜单。IO屏障完成后执行原PlugMan命令，不阻塞区域线程等待收尾。15秒超时取消卸载并恢复业务，不强行卸载未收尾操作。建议按单插件命令更新；批量/第三方直接调用卸载API没有命令上下文，卸载钩子会拒绝绕过收尾。

Paper BasicCommand的回调适配仅使用Brigadier公开builder/addChild与读取已核对的公开节点字段，卸载时恢复回调；没有修改PlugMan源码/JAR、类文件、字节码或调度器。PlugMan3.2.1缺少钩子移除API，清理其注册表自身条目；Folia26.2帮助缓存清理仅移除本插件命令引用。依赖版本改变须重新验证这些契约。SQL解析使用自行管理的单线程有界池并在卸载时关闭；JDBC驱动随卸载注销。

## 安全范围

有界单IO队列256、每玩家一个领取操作、最多256在途；展示缓存512人/2分钟、输入会话256/60秒、日志队列2048，停用清理。DB凭据在玩家物品/经济副作用前写入，失败/崩溃不自动重放；管理员须核对再处理。Minecraft背包、第三方经济/命令与SQL不能组成同一事务，不能保证任意第三方故障下自动补偿。MySQL保留适配，但本次只实际运行SQLite；没有完成80真人并发或长期堆分析，不能保证不存在所有OOM风险。

独立WkKit在线升级不适用于集成版，/kit update仅提示跟随JiuJiuTool正常源码构建更新，防止意外安装第二个插件。上游未完成v2重构草稿、无效草稿测试、IDE/Maven旧构建配置未纳入当前集成工程；已发布功能以v1.5.0有效路径迁入。
