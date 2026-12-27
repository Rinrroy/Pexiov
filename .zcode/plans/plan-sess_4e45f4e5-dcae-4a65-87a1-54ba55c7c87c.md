## Context｜修复范围
按审查报告第 1 节的优先级，处理全部 4 项 P1，以及直接关联的 B-1、B-2、A-2、A-8。只修改仓库并在本地验证，不部署、不推送，不做全仓格式化或无关重构。

### 1. 先保护反馈数据与磁盘
- 在 `feedback-server/server.py` 复用 `DEVICE_ID_RE`、限流桶和 `connect()`，保留客户端现有 UUID 协议。提交时同时限制设备和来源 IP，仅信任本机反代覆盖的来源头；限制每日附件总量、预留磁盘空间，并防止并发提交超额。
- 在同一文件系统暂存附件，数据库事务内插入记录并原子移入正式目录，失败时回滚并清理。`/mine` 只按设备查询，邮箱仅作联系方式。校验 MIME；`admin_server.py` 对新旧附件均强制二进制下载并设置 `nosniff`。
- 同步 `setup_tls.sh`、`setup_vps.py` 的 nginx 请求频率和并发限制，保留现有业务路由，避免重跑证书脚本覆盖站点。说明部署步骤，线上不做操作。

### 2. 修复四个客户端行为
- `ui/NexioPixivApp.kt`：沿用登录回调的页面级协程解析 `pixiv.me`；新链接取代旧请求，取消时不跳浏览器。
- `notify/FollowCheckReceiver.kt`、`data/FollowNotify.kt`、`data/SeriesStore.kt` 和 Gradle 依赖：保留原闹钟及用户设置，广播只提交唯一的 WorkManager 单次任务。复用现有检查逻辑，区分完成、跳过、失败与取消，按子任务成功时间写冷却，避免重复通知。
- `RecommendScreen.kt`、`RecommendViewModel.kt`：参考 `FeedViewModel`，换号时取消旧请求、清空三栏缓存并重载，拒绝旧账号迟到的结果。仅增加 Compose key 无法解决 `loaded` 缓存问题。
- `MainActivity.kt`、`NovelReaderSettings.kt`、`NovelReaderScreen.kt`：仅让栈顶分页阅读器在开关开启时消费音量键，复用 `turnPagedBy`；退出、遮盖或连读返回后正确恢复按键归属。

### 3. 对齐渲染源码与版本
核实并固定 SoftGlass 0.1.12 上游提交，更新 `renderer/`，保留 `LocalGlassInTransit` 和 Android 构建适配，不恢复已移除的降采样。同步版本、README 和 `docs/softglass-0.1.12-pexiov1.patch`。若不能核实上游来源，不引入未经验证的源码，先将声明纠正为实际基线并明确标注升级未完成。

### 验证
- 用临时 SQLite 和临时附件目录运行 Python 回归测试，覆盖正常提交、限流与配额、写入失败清理、查询隔离和历史附件下载；检查部署脚本语法，有 nginx 时验证配置。
- 补充客户端可独立测试的状态与取消逻辑，验证渲染补丁可重放；运行项目护栏、`:app:ktlintCheck :app:testDebugUnitTest :app:assembleDebug`。
- 有可用设备时验证链接连续打开、追更失败重试、换号、阅读器返回和玻璃转场。若 SDK、补丁依赖或设备缺失，逐项报告未验证内容与阻塞原因。