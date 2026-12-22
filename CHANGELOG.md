# 更新日志

## 1.1.2-compensation-test2（2026-12-09，本机测试服线）

- 同一玩家已有未决礼包操作时，保留原凭据并提示联系管理员；数据库故障仍单独记录。保留补偿喵及既有发奖、领取审计与防重复规则。

## 1.1.0-kits-test4（2026-12-06，本机测试服线）

- 移除新人自动发放逻辑和默认配置，保留邮箱上线提醒、玩家身份索引与既有领取数据。
- 礼包管理13项属性、说明、状态与聊天输入提示汉化；支持中文确认、取消与开关输入，保持配置键和命令兼容。
- 中文标签和说明由语言文件配置，既有语言文件缺项时读取内置默认值。


## 1.1.0-kits-test3（2026-12-06，本机测试服线）

- 支持PlugManX3.2.1单插件reload/unload/disable/restart：异步暂停新领奖、收尾凭据与IO、实体线程关闭菜单，再交回PlugMan；15秒未收尾则恢复业务并取消卸载。
- 修复跨ClassLoader旧菜单Shift取物；覆盖菜单、预览、邮箱与各编辑页面，给原无Holder管理入口加身份标记，重载期间拒绝新页面及过期编辑回调。
- 清理帮助缓存旧命令引用、JDBC驱动、SQL解析线程池和静态插件引用；保留原hat/suicide、礼包及补偿数据与配置。
- 新增热重载命令边界测试。全部修改由源码正常编译，未修改其他插件JAR或字节码。

## v1.5.0（2026-11-04）

### 中文

- **默认存储改为 SQLite**：新增 `Storage.Type`，支持 `SQLITE`、`MYSQL` 和 `YAML`。首次启用 SQLite 时导入现有玩家领取记录、邮件、CDK 和礼包 YAML 数据；旧配置中显式启用 `MySQL.Enable` 的服务器继续使用 MySQL。
- **减少 YAML 磁盘操作**：更新内存配置后合并延迟写入，不再每次保存后重新读取整个文件；插件重载和关闭时写入待保存数据。
- **优化礼包数据库写入**：导入和保存礼包组时批量查询已有礼包，减少逐条数据库查询。
- **Folia 加载适配**：加入 `folia-supported` 声明，并替换版本检查与 YAML 保存中的 Bukkit 调度器调用。Folia 的其他运行路径仍需在实际服务器上验证。
- **连接池配置**：为 Druid 空闲连接检测设置 `SELECT 1`，消除缺少验证查询的日志。
- **构建**：使用 Java 21 打包，插件类保持 Java 8 字节码。

升级前请备份现有 YAML 文件和数据库。旧配置未设置 `Storage.Type` 且未启用 MySQL 时，升级后默认使用 SQLite。

### English

- **SQLite is the default storage backend.** Added `Storage.Type` with `SQLITE`, `MYSQL`, and `YAML` options. The first SQLite startup imports existing player, mail, CDK, and kit YAML data. Servers with `MySQL.Enable: true` continue to use MySQL.
- **Reduced YAML disk I/O.** Changes are kept in memory and saved in batches after a short delay. Pending changes are saved on plugin reload and shutdown.
- **Faster kit database writes.** Kit group imports and saves now fetch existing kits in batches instead of querying each kit separately.
- **Folia loading support.** Added the `folia-supported` declaration and replaced Bukkit scheduler calls in version checking and YAML saving. Other Folia runtime paths still require server validation.
- **Connection pool validation.** Added `SELECT 1` for Druid idle connection checks.
- **Build.** Package with Java 21 while retaining Java 8 bytecode for plugin classes.

Back up existing YAML files and databases before upgrading. Legacy configurations without `Storage.Type` and without MySQL enabled will use SQLite by default.

## v1.4.9（2026-11-03）

- **MySQL 数据访问**：改用 MyBatis-Plus 管理玩家领取记录、邮件、CDK 和礼包数据，并启用分页插件；保留现有玩家、邮件和 CDK 表结构及表前缀兼容。
- **礼包数据迁移**：MySQL 启动时幂等导入 `Kits/*.yml`，以数据库已有数据为准，并保留空礼包组和完整礼包配置。切回 YAML 模式时不从数据库同步数据。
- **编辑器分页**：礼包组和组内礼包列表改为异步分页查询；切页或关闭界面后，过期查询结果不会覆盖当前界面。
- **邮件领取修复**：按玩家背包实际接收数量扣减邮箱记录，避免领取相同堆叠物品时数量被合并或丢失。
- **版本兼容**：使用 Java 8 字节码构建，`api-version` 固定为 `1.13`；适配目标包含 Minecraft 1.8–1.21 和 26.3。仅在 Folia 服务器调用 Folia 调度，其他核心使用 Bukkit 调度。
- **物品数据兼容**：更新 NBT-API，统一通过 NBT-API 读写物品标签，兼容旧版物品 NBT 与新版数据组件。

> 注意: 本次更新重构SQL表和语句,MYSQL服务器使用该版本之前,需要先备份之前的数据,以防造成不可逆的损失.

# 1.1.0-kits-test2 — 2026-12-06

- 后台服实际验证领取、补偿邮箱、实体礼包与兑换码；已使用/不存在的兑换码明确提示业务拒绝，不再打印无意义 SQL 异常堆栈。真实数据库错误仍记录日志，核销事务与防重规则不变。
- 修复创建全新礼包时对 ConcurrentHashMap 使用 null 键导致的异常与未决锁；缺失路径正确返回空，随后创建目标配置。
- 修复首次添加可选属性找不到礼包所在配置的问题，新增次数、命令和经济属性正确写回原分组；添加对应回归测试。
