# NnmBot

Warframe QQ Bot - Modular Architecture

## 开发入口

`docs/` 是本地开发文档，不随代码仓库提交；下述 `docs/` 路径仅供持有本地文档的开发环境参考。

新开发会话先阅读：

1. [`AGENTS.md`](AGENTS.md)：仓库级开发约定和运行边界。
2. `docs/项目架构与开发约定.md`：项目目标、前后端仓库、
   Warframe 参考项目、数据表与 JSON 来源、当前实现和验证边界。
3. `docs/README.md`：现行文档索引和按任务选择的阅读顺序。

当前命令、表及 JSON 来源的完整清单见
`docs/reference/命令与数据目录.md`；
命令用途与返回语义见 `docs/Warframe数据与命令实现.md`。
QQ Markdown 关联按钮目前仅有
`docs/命令模板数据约定.md`，尚未修改运行时代码。

动态 WorldState、仲裁排期和周紫卡数据按运行时刷新，在每个 JVM 内存中持有快照；人工白名单只保留物品别名、术语/黑话、仲裁精华和紫卡自定义别名，持久化到独立 `wf_community_*` 表。

## 配置分层

项目默认运行配置放在 `nnm-app/src/main/resources/` 下的三个 YAML 文件中。

| 文件 | 职责 |
| --- | --- |
| [`application.yml`](nnm-app/src/main/resources/application.yml) | 基础设施，包括 Spring、数据库、Redis、Sa-Token、对象存储与 RDT。 |
| [`application-system.yml`](nnm-app/src/main/resources/application-system.yml) | `nnm.*` 应用配置，包括 Agent 授权、机器人渠道、通知、业务线程池、HTTP、OCR、渲染及管理端。 |
| [`application-warframe.yml`](nnm-app/src/main/resources/application-warframe.yml) | Warframe 业务差异；由各业务配置属性分别绑定论坛、拉取、查询和缓存。 |

`application.yml` 显式导入另两个文件，正常启动不需要额外激活 profile。
Warframe 来源地址、刷新策略和静态数据导入位于 `warframe.pull.*`。`HttpExchange` 声明固定协议，通用 HTTP 策略由 `nnm.system.http` 提供。
各 `@ConfigurationProperties` 类型提供默认值。常用配置和执行资源预算直接填写在 YAML 中，无需创建 `.env` 或设置 IDEA 环境变量。`${user.dir}` 表示当前 JVM 的工作目录。

可执行 JAR 默认写入同级目录下的 `logs/nnmbot.log`，IDE 或 Maven 启动时使用工作目录下的 `logs/`。可用 `logging.file.path` 指定其他可写目录。跨日后第一条日志或当日分片达到 5 MB 时，Logback 将旧文件压缩为 `yyyy-MM-dd.序号.log.gz`，归档保留最多 14 天、合计最多 200 MB。旧版未压缩的历史文件保持原样。

NnmBot 始终使用 Redis 与多实例协调，包括仅运行一个实例。租约、超时和保留参数使用 `nnm.cluster.*`，没有本地运行开关。
需要离线测试模式时分别关闭两者；RDT 节点身份租约与机器人 owner lease 也分别管理。

Warframe 属性由 `WarframePropertiesConfiguration` 集中注册，各业务域的属性类分别绑定并校验：

- `warframe.forum.*` 管理论坛链接和附件策略。
- `warframe.pull.*` 管理官方、Market 和独立运行时来源。
- `warframe.query.*` 管理周期、仲裁、世界状态与订阅查询。
- `warframe.cache.*` 管理 JVM 本地业务缓存。WorldState 与仲裁等快照由各 JVM 保存在内存。
- `warframe.community.*` 管理人工资料导入与预览。

`storage.*` 由应用绑定并传给 MinIO SDK。论坛附件策略使用独立的 `warframe.forum.storage.*`。

`nnm.bot.channels.onebot` 保存 OneBot 共用的协议与传输参数，启动时由 Java 映射其中的 Shiro 参数。
`nnm.bot.channels.qq` 保存 QQ 官方回复和素材上传策略，账号凭据与网关参数由管理端按实例保存在 `bot_qq_official_config`。
图片模板只绑定命令展示 DTO；图标 URL、背景 URL 和文字按真实字段名取值，
不再使用 `render.template-assets` 或渲染器注入的全局图片变量。
字段清单、多样式模板及缺图处理见 `docs/命令模板数据约定.md`。
`nnm.executor` 是本机共享线程池、调度器和并发背压预算，位于 `application-system.yml`。
RDT 执行策略和 Warframe 拉取周期分别放在对应配置文件。

### AstrBot 联调

`application-system.yml` 的 `nnm.agent` 定义会话时限和调用预算。共享密钥默认留空，Java 拒绝签发 Agent 会话，普通命令仍可用。

[命令与 MCP 开发指南](nnm-mcp/README.md) 包含调用顺序、身份核验和调试方法。普通消息继续按实例能力分工，MCP 使用 `nnm.agent.tools` 下的 `world-state`、`market`、`wiki`、`subscription`、`maintenance` 五个开关。两端共用命令启用状态、人员权限、冷却和积分策略。群工具要求机器人与群已绑定。免费公开查询可由未绑定个人账号的发言人使用，订阅和积分操作沿用原命令的成员要求。AstrBot 通过 OneBot 或 QQ 官方适配器转交本条群角色，Java 无需同时收到消息。发送「nnm 状态」检查入口与角色，发送「nnm 工具列表」查看实际授权范围。

在 Java 启动工作目录的 `config/application.yml` 填写以下内容。IDEA 默认从仓库根目录启动，使用 `config/application.yml`。若从 `nnm-app` 目录启动，则使用 `nnm-app/config/application.yml`。两个路径均已被 Git 忽略，只需填写实际工作目录下的那一份。

```yaml
nnm:
  agent:
    secret: ''
```

把 AstrBot 进程的 `NNM_AGENT_SECRET` 原值填入单引号内，至少 32 个字符。首次部署时只生成一次随机值，两端共用。不要把真实密钥写入受版本管理的配置、日志或聊天。重启 Java 后在已绑定的群内单独发送 `nnm 状态`，验证服务认证、群身份和工具目录，不消耗积分。

### 执行资源预算

每个 JVM 的 Hikari 连接上限默认 100，最小空闲 2，分别由 `spring.datasource.hikari.maximum-pool-size` 和 `spring.datasource.hikari.minimum-idle` 控制。
多实例共享数据库的连接总额，按各实例峰值、其他客户端和管理预留分配。RDT 默认采样当前 JVM 的 CPU，
`rdt.admission.cpu-source` 可选 `PROCESS`、`SYSTEM` 和 `MAX`，数据库有连接等待者时也会暂停新任务准入。

| 入口 | 当前预算 | 执行方式 |
| --- | --- | --- |
| `nnm.executor.platform.task` | 核心/最大线程 2/2，队列 4 | 图片渲染平台线程池，Playwright 同一浏览器的截图串行执行。 |
| `nnm.executor.virtual.application-concurrency` | 64 | 命令派发按任务创建虚拟线程，满载时派发线程等待。 |
| `nnm.executor.virtual.connection-concurrency` | 4 | OneBot、QQ 的建连和账号探测，满载时立即拒绝。 |
| `nnm.executor.platform.scheduler` | 常规 2，生命周期 2，刷新 2 | 分开处理进度轮询、心跳重连和外部刷新，官方文件应用另用单线程。 |
| `nnm.executor.platform.admin-workers` / `admin-queue-capacity` | 4 / 64 | 管理任务独立排队，满载立即拒绝。数据集重建使用独立的单并发虚拟线程执行器。 |
| `nnm.executor.command-ingress` | 32 条，最长排队 10 秒 | 命令等待队列，同时限制单条和总编码字节数。 |
| `nnm.executor.computation` | OCR 在途量 1，排队 5 秒，结果 30 秒 | OCR 使用独立池，渲染与 OCR 的总时限从提交时开始计算。 |
| `nnm.bot.channels.qq.gateway.inbound` | 1 个工作线程，队列 16 | QQ SDK 统一处理 Gateway 普通消息、群激活和成员事件，满载时立即拒绝。 |
| `nnm.executor.virtual.status-sse-concurrency` | 32 | 管理端状态 SSE 写入的虚拟线程并发。 |
| `nnm.jmcomic.download-threads` / `max-concurrent-tasks` | 4 / 2 | 前者是图片下载线程池；后者是完整下载及 PDF 处理流程的信号量。 |
| `nnm.bot.channels.qq.media-upload` | 4 个工作线程，队列 8 | QQ SDK 的平台线程分片池，由应用创建并按进程共享。 |
| `nnm.bot.channels.onebot.shiro.task-pool` | 核心/最大线程 2/4，队列 100 | SDK 自建 Spring 线程池，随全局虚拟线程开关选择线程工厂。 |

`CallerRuns` 在池/队列饱和时让提交者执行任务，因此池线程数不是严格的全局业务并发上限；
需要严格限制某项业务资源时，在完整资源生命周期设置独立许可。
修改容量时还应评估虚拟任务持有的对象、JM 图片解码和 Chromium 内存，而不只计算线程栈。

## Modules

| Module | Description |
|--------|-------------|
| nnm-common | Common utilities, exceptions, HTTP client, API response |
| nnm-qq-sdk | QQ official bot HTTP, endpoint catalog, Gateway protocol and media transport SDK |
| nnm-core | Bot core: plugin SPI, message dispatch, events, executor config, channel adapters and image rendering |
| nnm-warframe | Warframe domain: world state, market, change detection |
| nnm-admin | Admin REST API: authentication, bot management |
| nnm-app | Application entry point, assembles all modules |

## Requirements

- Java 21+
- Maven 3.9+
- PostgreSQL (development and production)
- Redis (shared sessions, RDT queues, schedules and connection ownership)
- H2 (automated tests only)

## Quick Start

```bash
# Configure PostgreSQL and Redis. Use the sibling RDT checkout or a matching local snapshot.
# See docs/RDT接入与多实例运行.md.
sh mvnw -pl nnm-app -am -Dmaven.test.skip=true spring-boot:run
```

IDEA 的 `NnmBotApplication` 和 Maven 的 `spring-boot:run` 默认使用 256 MiB 初始堆、1,280 MiB 最大堆。G1 的堆空闲比例范围为 30%～50%，周期回收按 JDK 21 默认设置关闭，常规垃圾回收照常运行。直接运行 Java 进程时需由启动器传入 JVM 参数。

When `../redis-distributed-toolkit/rdt-queue-spring-boot-starter/pom.xml` exists, the
`local-rdt` Maven profile includes the RDT modules used by NnmBot. Run the two
repositories' Maven commands sequentially because they share RDT output directories.
The default queue and scheduler paths require Redis. Optional JDBC compensation for
capacity-rejected group notifications is off by default. To enable it, use
`outbox.sql` and `inbox.sql` from the matching RDT version under
`rdt-consistency-jdbc-starter/src/main/resources/sql/postgresql/`.
Qualify the table references with the `nnmbot` schema and run both scripts
in the application database. Then set `rdt.consistency.enabled: true` and restart
the participating nodes.
The relay stores the original envelope, including notification content, and keeps
published rows for one hour. Inspect exhausted deliveries separately. Do not
automatically resend unknown outcomes.

Scheduled notifications store the request in PostgreSQL before advancing the shared
`bot-notification-jobs` deadline. Each execution rechecks database eligibility under
a row lock and restores the next scheduled time. A 30-second cron covers missed
wake-ups, stale submissions and expired history. Run all participating nodes on
the same scheduler version before relying on earlier deadlines.

Robot instances and protocol connection settings are created in the admin UI and stored in
PostgreSQL. YAML files are not a robot-instance configuration source.

Distributed business mode is enabled in `application-system.yml`; RDT infrastructure is configured independently in `application.yml`. Each concurrent application
node needs a unique, stable `rdt.instance.id`. The local default is `nnmbot-1`.
See `docs/RDT接入与多实例运行.md` for module boundaries,
queue semantics, shared storage requirements and two-node verification.

Database schemas are managed manually during the current development phase. Execute
`sql/init.sql` against PostgreSQL when creating or rebuilding a local database.
Hibernate validates entity mappings at startup and does not create or update tables
automatically. Application tables use the `nnmbot` schema.

### 社区解析映射

解析映射只补充官方目录无法唯一确认的关联、业务规则和展示文本。新增类型先明确调用方、允许的原值、目标数据集和候选数量，再更新 `WarframeCommunityMappingScope`、管理端校验、消费方及 SQL 约束。管理页使用后端下发的类型分组与录入提示。当前升级顺序见 [数据库说明](sql/README.md#开发库)。

### PostgreSQL permissions

The role in `spring.datasource.username` must be able to use the application schema and modify
the RBAC data written during startup. If `nnmbot` was created by a different
database role, run the following once as the schema owner or a PostgreSQL
administrator, replacing `nnmbot` with the actual application role when needed:

```sql
GRANT CONNECT ON DATABASE nnmbot TO nnmbot;
GRANT USAGE, CREATE ON SCHEMA nnmbot TO nnmbot;
GRANT SELECT, INSERT, UPDATE, DELETE, REFERENCES, TRIGGER
    ON ALL TABLES IN SCHEMA nnmbot TO nnmbot;
GRANT USAGE, SELECT, UPDATE
    ON ALL SEQUENCES IN SCHEMA nnmbot TO nnmbot;
ALTER DEFAULT PRIVILEGES FOR ROLE nnmbot IN SCHEMA nnmbot
    GRANT SELECT, INSERT, UPDATE, DELETE, REFERENCES, TRIGGER
    ON TABLES TO nnmbot;
ALTER DEFAULT PRIVILEGES FOR ROLE nnmbot IN SCHEMA nnmbot
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO nnmbot;
```

The `FOR ROLE` value must be the role that will execute the SQL scripts; omit it only when
running the command as that same role.

`permission denied for schema nnmbot` means the connection reached PostgreSQL
successfully but the configured role is missing at least the schema `USAGE`
privilege. Restarting the application does not change PostgreSQL grants.

The development script compiles all reactor modules first, then starts `nnm-app`
with each module's current `target/classes`. This avoids loading stale internal
module JARs from the local Maven repository and does not create a production package.

## 缓存与失效

先按数据的归属排查。一次查询可能复用官方资料、行情和图标，最后仍要执行浏览器截图。TTL 只决定可复用多久，后台采集的时间由各自调度器决定。容量是每个进程、每个区域的上限，可能提前淘汰，多实例的本地内存开销需要分别计算。

### Warframe 本机查询

[application-warframe.yml](nnm-app/src/main/resources/application-warframe.yml) 的 `warframe.cache` 集中管理下表。
[WarframeCacheProperties](nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/config/cache/WarframeCacheProperties.java) 定义区域和覆盖优先级，[WarframeCacheConfiguration](nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/config/WarframeCacheConfiguration.java) 负责注册。容量和写入有效期必须为正，期限至少 1 毫秒。普通读取不续期。

| 查什么 | 本机默认预算 | 怎么失效 |
|---|---|---|
| 官方与社区资料 | 每数据集快照 4 条 / 8 小时。普通记录 128 条 / 1 小时，语言 10,000 条 / 6 小时 | 按版本隔离，资料变更时主动失效。未命中默认只留 45 秒。手工 SQL 不触发应用通知 |
| 大型关系记录 | 掉落表 16、奖励池 32、赏金和遗物各 64 条，均为 1 小时 | `datasets` 下的域级配置优先于通用默认值 |
| 市场 | 目录 64 条 / 6 小时，订单 32 条 / 30 秒，拍卖 32 条 / 60 秒，统计 64 条 / 1 小时 | 独立保存分页前的结果，翻页不延长报价时效 |
| 官方紫卡周成交 | 4 条 / 28 天 | 按平台留最近一次成功快照。采集失败或超过一周标旧，失败不重新写入，过期后显示暂不可用 |
| 世界状态解析 | 16 条 / 30 秒 | 与原始快照、静态资料版本关联。读取时仍过滤过期条目。第三方赏金补全按本轮截止复用，缺失的随世界状态刷新再取 |
| 整卡 PNG | 32 条且合计最多 32 MiB | 静态场景最长 1 小时，通知 30 秒，实时场景只合并同时请求。详见下方渲染章节 |

### 渠道、共享状态与文件

| 位置 | 复用内容和生命周期 | 维护边界 |
|---|---|---|
| Java 机器人进程 | 消息防重 16,384 条 / 10 分钟，路由回执 2 分钟。冷却记录 8,192 条 / 24 小时，群名片 16,384 条 / 24 小时，引用附件摘要 4,096 个索引 / 30 分钟 | [核心配置](nnm-core/src/main/java/com/nnm/bot/core/config) 分开管理。实际命令冷却按命令设置。观察时间写入合并窗口 30 秒，最多 8,192 条，观察数据保留 30 天 |
| 路由、模板和动态来源 | 拓扑默认每 60 秒复查。模板按主题替换，世界状态、仲裁等按来源更新 | 以最新有效快照服务，更新失败时按来源规则保留已有数据。这类常驻快照没有通用逐条 TTL |
| MCP 和确认操作 | 会话 60 秒、回执 15 分钟、一次性票据 30 秒、委托 15 分钟、订阅确认 2 分钟，每区 512 条。轮换补录确认单独 256 条 / 2 分钟 | [application-system.yml](nnm-app/src/main/resources/application-system.yml) 的 `nnm.agent` 和 `warframe.rotation-entry`。清除会中断会话或丢失防重依据 |
| 浏览器及发送渠道 | 公共素材内存 16 MiB、磁盘 128 MiB，共用来源期限且最长 7 天。QQ 的 `file_info` 最多 512 条、最长 10 分钟 | 缩略图共用原图预算和截止时间。成图命中可跳过截图，上传凭据命中可跳过上传。JM 成品缓存另保留 15 分钟 |
| Redis 业务数据 | 周仲裁评分、轮换确认、Twitch 掉落、紫卡热度按业务周期或来源截止管理。市场排行按样本窗口维护，未对每个样本设 TTL | 由各业务写入端维护。不要按普通 JVM 缓存的 TTL 统一清理 |
| 通知与基础设施 | 通知结果可查 15 分钟，附件在对象存储保留 24 小时。RDT 调度结果默认保留 1 天 | 登录态、机器人连接租约、队列与分布式调度有各自的一致性要求。不要通过清空 Redis 来刷新游戏资料 |

AstrBot 是另一个进程。聊天历史、检索、上一轮业务明细和攻略短期记忆的容量与期限见 [NNM Agent 使用与开发指南](../astrbot_plugin_nnm_agent/README.md)，重启 Java 不会清空它们。

## Render Engine

Playwright is the built-in image renderer. The default `nnm.system.render.engine=auto`
selects an available provider in priority order. Set it to `playwright` to choose Chromium
explicitly. Templates declaring `nnm-card-layout` use the shared Chromium workers.
PDFBox handles JM document assembly separately.

Trusted external render engines can implement `RenderEngineProvider` and register through
Java `ServiceLoader`. External JAR discovery is disabled by default; see
`docs/项目架构与开发约定.md` for the plugin contract and security boundary.

默认主题的 Material Design 3 模板使用浏览器 Grid/Flexbox，由内置 Playwright Chromium 按 DPR 2 输出 PNG。运行环境需提前安装与 Maven Playwright 版本对应的 Chromium 和系统运行依赖。Noto Sans SC Variable 来自 Fontsource 5.3.1 并随应用 JAR 发放，许可证位于 `nnm-core/src/main/resources/render/fonts`。超过单图像素上限的命令结果优先在卡片行间分页，最多 8 页，并受累计字节限制。

### 调度和缓存

固定刷新周期随任务代码维护。节点启动及每 20 分钟定时检查时，先查启用主题清单，再按主题串行加载。单个主题的全部场景一起替换，失败时保留该主题上次的快照。保存模板后本节点和广播接收节点只刷新受影响的主题。性能快照上报和官方审批轮询分别由各自的调度器每 5 秒触发。

WM 普通订单和拍卖各缓存最多 32 份分页前的快照，默认分别保留 30 秒和 60 秒，可通过 `warframe.cache.market-orders.expire-after-write` 和 `warframe.cache.market-auctions.expire-after-write` 调整。业务查询和展示映射完成后，按命令、场景、模板正文和完整展示快照复用本机成图。

| 场景 | 默认复用时长 |
|---|---|
| 使用说明、帮助、翻译、紫卡融合、遗物查询 | 写入后 1 小时，含动态时间字段时仅合并在途渲染 |
| 跨群订阅通知 | 写入后 30 秒，由 `warframe.cache.notification-image-ttl` 配置 |
| 行情、世界状态等其余查询 | 仅同时渲染相同内容时合并，完成即释放 |
| 签到、击剑、个人订阅列表的业务结果 | 独立渲染 |

所有保留的 PNG 共享 32 条、32 MiB 的预算。`warframe.cache.world-state-images.expire-after-write` 是全局有效期上限，默认 1 小时。命中不续期，素材不齐全的图不写缓存。模板正文、报价、订阅条件或倒计时变化时会换键。各群独立选择模板、收件人和按钮，复用范围仅限图片。通过 `nnm.image.requests` 的 `command` 和 `event` 标签区分命中、重新渲染及并发合并。

Playwright 的公共图片缓存由工作实例共享，默认使用 16 MiB 内存和 128 MiB 本地磁盘，重启后按需读回。最多保留 7 天，来源剩余有效期更短时提前失效。每个实例使用独立的 `data/render-assets` 目录。可通过 `nnm.system.render.playwright` 下的 `asset-cache-directory`、`asset-cache-ttl` 和 `max-disk-asset-cache-bytes` 调整目录、期限和磁盘预算，磁盘预算为 0 时仅保留内存缓存。渲染日志分别记录浏览器初始化、素材加载与截图耗时。

多个 Chromium 实例请求同一公共图标时，新页面可等待旧页面已解码并通过缓存校验的结果。每页共用 `nnm.system.render.playwright.asset-join-timeout` 等待预算，默认 350 毫秒，设为 0 可关闭合并。超时、上游不允许缓存或首个页面退出时由原页面自行加载。不会跨线程使用 Playwright 对象。

模板在小尺寸的 `img` 上用 `data-nnm-thumbnail` 标出允许缩放的位置。大学习、裂缝、入侵、商店、材料和紫卡等场景的货币、元素与物品小图适用。首次请求仍加载原图。再次访问已缓存的公共位图时，长边大于 160 且不超过 2048 像素的图标可生成等比缩略图。缩略图和原图使用独立键，共用字节预算和到期时刻。同一页面还需要大图或缩放失败时仍使用原图。

新增标记前按「最大 CSS 长边 × 截图倍率」核对像素需求。以 2 倍截图为例，80 CSS 像素正好用满 160 像素。更大的封面、战甲立绘、卡面和带文字的图片保留原图。缩略图减少重复解码大图的开销，仍需浏览器排版和截图。放大查看或提高截图倍率时可能损失细节，调整样式后应复查尺寸。

- `nnm.bot.event` 按 `event` 统计 `asset.memory.hit`、`asset.disk.hit`、`asset.thumbnail.hit`、`asset.join`、`asset.join.timeout`、`asset.miss`。按 `asset.hit / (asset.hit + asset.miss)` 计算参与复用的请求中免回源的比例，缩略图命中可能同时计入内存或磁盘命中。
- `nnm.bot.stage` 按 `stage` 记录 `renderWait`、`workerWait`、`asset.download`、`asset.join.wait`、`asset.disk.read`、`asset.disk.write`、`asset.thumbnail`、`asset.decode`、`layout` 和 `capture`。解码指标取单页从图片加载完成到解码就绪的最大等待，包含调度延迟。截图含 PNG 编码，原 `screenshot` 仍含布局。并行阶段和汇总阶段不能相加。

WM 的 MOD 和赋能优先使用已采纳交易目录的完整图。若本机访问图片受限，可用 `nnm.system.render.playwright.chromium-args` 配置 Chromium 的网络代理，保留当前需要的启动参数。该配置只影响浏览器，地址按实际环境设置。

### 截图与轮换数据

截图通过 Playwright Java 无头启动完整 Chromium。使用对应版本的 Playwright Java CLI 执行 `install --no-shell chromium`，安装和运行使用同一用户或相同的 `PLAYWRIGHT_BROWSERS_PATH`。Linux 需安装 Chromium 系统依赖。

[Wiki 轮换仓库](https://github.com/RC31RC/warframe-wiki-rotation-nnm) 独立采集玩家上报。机器人启动 30 秒后首次拉取，此后每小时检查标签，仅在版本改变时下载 JSON。设置 `warframe.pull.rotation-wiki.enabled: false` 只用人工确认。

For the current backend module and responsibility map, see
`docs/项目架构与开发约定.md`.

## Architecture

```
Spring Boot 4.0 + Spring Modulith
├── Event-driven inter-module communication
├── Plugin SPI for bot commands
├── Strategy pattern for change detection
├── Virtual threads (Java 21) for async processing
└── Resilience4j for external API fault tolerance
```
