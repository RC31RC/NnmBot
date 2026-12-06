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

运行配置统一放在 `nnm-app/src/main/resources/`，仅保留三个 YAML 文件：

| 文件 | 职责 |
| --- | --- |
| [`application.yml`](nnm-app/src/main/resources/application.yml) | 基础设施，包括 Spring、数据库、Redis、Sa-Token、对象存储与 RDT。 |
| [`application-system.yml`](nnm-app/src/main/resources/application-system.yml) | `nnm.*` 应用配置，包括机器人渠道、通知、业务线程池、HTTP、OCR、渲染及管理端。 |
| [`application-warframe.yml`](nnm-app/src/main/resources/application-warframe.yml) | Warframe 业务差异；由各业务配置属性分别绑定论坛、拉取、查询和缓存。 |

`application.yml` 显式导入另两个文件，正常启动不需要额外激活 profile。
Warframe 来源地址、刷新策略和静态数据导入位于 `warframe.pull.*`。`HttpExchange` 声明固定协议，通用 HTTP 策略由 `nnm.system.http` 提供。
各 `@ConfigurationProperties` 类型提供默认值。YAML 列出常用覆盖项、环境变量入口和执行资源预算。
NnmBot 始终使用 Redis 与多实例协调，包括仅运行一个实例。租约、超时和保留参数使用 `nnm.cluster.*`，没有本地运行开关。
需要离线测试模式时分别关闭两者；RDT 节点身份租约与机器人 owner lease 也分别管理。

Warframe 属性由 `WarframePropertiesConfiguration` 集中注册，各业务域的属性类分别绑定并校验：

- `warframe.forum.*` 管理论坛链接和附件策略。
- `warframe.pull.*` 管理官方、Market 和独立运行时来源。
- `warframe.query.*` 管理周期、仲裁、世界状态与订阅查询。
- `warframe.cache.*` 管理 JVM 本地业务缓存。WorldState 与仲裁等快照由各 JVM 保存在内存。
- `warframe.community.*` 管理人工资料导入与预览。

外部 YAML 或启动参数应同步使用新前缀；既有显式 `NNM_WARFRAME_*` 环境变量继续可用。
`storage.*` 由应用绑定并传给 MinIO SDK。论坛附件策略使用独立的 `warframe.forum.storage.*`。

`nnm.bot.channels.onebot` 保存 OneBot 共用的协议与传输参数，启动时由 Java 映射其中的 Shiro 参数。
`nnm.bot.channels.qq` 保存 QQ 官方回复和素材上传策略，账号凭据与网关参数由管理端按实例保存在 `bot_qq_official_config`。
图片模板只绑定命令展示 DTO；图标 URL、背景 URL 和文字按真实字段名取值，
不再使用 `render.template-assets` 或渲染器注入的全局图片变量。
字段清单、多样式模板及缺图处理见 `docs/命令模板数据约定.md`。
`nnm.executor` 是本机共享线程池、调度器和并发背压预算，位于 `application-system.yml`。
RDT 执行策略和 Warframe 拉取周期分别放在对应配置文件。

### 执行资源预算

以下是 4GB 机器、数据库连接池上限 5 的初始配置，不代表容量压测结论。

| 入口 | 当前预算 | 执行方式 |
| --- | --- | --- |
| `nnm.executor.platform.task` | 核心/最大线程 2/2，队列 50 | OCR 与图片渲染共享的平台线程池。 |
| `nnm.executor.virtual.application-concurrency` | 64 | 命令派发、管理长任务和快照重建共用，每个任务使用一个虚拟线程。 |
| `nnm.executor.virtual.connection-concurrency` | 4 | OneBot、QQ 的建连和账号探测，满载时立即拒绝。 |
| `nnm.executor.platform.scheduler` | 2 | Spring 平台线程调度器。 |
| `nnm.executor.command-ingress` | 32 条，最长排队 10 秒 | 命令等待队列，同时限制单条和总编码字节数。 |
| `nnm.executor.computation` | OCR 在途量 1，排队 5 秒，结果 30 秒 | 共用 CPU 池，同时限制 OCR 在途量与等待时长。 |
| `nnm.bot.channels.qq.gateway.inbound` | 1 个工作线程，队列 16 | QQ SDK 统一处理 Gateway 普通消息、群激活和成员事件，满载时立即拒绝。 |
| `nnm.executor.virtual.status-sse-concurrency` | 32 | 管理端状态 SSE 写入的虚拟线程并发。 |
| `nnm.jmcomic.download-threads` / `max-concurrent-tasks` | 4 / 2 | 前者是图片下载线程池；后者是完整下载及 PDF 处理流程的信号量。 |
| `nnm.bot.channels.qq.media-upload` | 4 个工作线程，队列 8 | QQ SDK 的平台线程分片池，由应用创建并按进程共享。 |
| `nnm.bot.channels.onebot.shiro.task-pool` | 核心/最大线程 2/4，队列 100 | SDK 自建 Spring 线程池，随全局虚拟线程开关选择线程工厂。 |

通用异步和定时任务统一使用 `ExecutorConfig` 管理的有界执行资源；Warframe 不再保留
旧社区下载/解析专属执行器，也不向 `nnm.executor` 注册业务专属属性。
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
# Configure PostgreSQL and Redis, and install the local RDT dependency first.
# See docs/RDT接入与多实例运行.md.
sh mvnw -pl nnm-app -am -Dmaven.test.skip=true spring-boot:run
```

Robot instances and protocol connection settings are created in the admin UI and stored in
PostgreSQL. YAML files are not a robot-instance configuration source.

Distributed business mode is enabled in `application-system.yml`; RDT infrastructure is configured independently in `application.yml`. Each concurrent application
node needs a unique, stable `INSTANCE_ID`; the local default is `local-1`.
See `docs/RDT接入与多实例运行.md` for module boundaries,
queue semantics, shared storage requirements and two-node verification.

Database schemas are managed manually during the current development phase. Execute
`sql/init.sql` against PostgreSQL when creating or rebuilding a local database.
Hibernate validates entity mappings at startup and does not create or update tables
automatically. Application tables use the `nnmbot` schema.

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

## Render Engine

The render engine is auto-selected based on environment:
- **openhtmltopdf** (default): Lightweight, CSS3 support, zero external dependencies
- **Playwright**: Full Chrome rendering, set `nnm.system.render.engine=playwright` in config

Override via `application-system.yml`:
```yaml
nnm:
  system:
    render:
      engine: auto  # auto | openhtmltopdf | playwright
```

Trusted external render engines can implement `RenderEngineProvider` and register through
Java `ServiceLoader`. External JAR discovery is disabled by default; see
`docs/项目架构与开发约定.md` for the plugin contract and security boundary.

默认主题的 Material Design 3 模板使用浏览器 Grid/Flexbox，由内置 Playwright Chromium 按 DPR 2 输出 PNG。运行环境需提前安装与 Maven Playwright 版本对应的 Chromium 和系统运行依赖。Noto Sans SC Variable 来自 Fontsource 5.3.1 并随应用 JAR 发放，许可证位于 `nnm-core/src/main/resources/render/fonts`。超过单图像素上限的命令结果优先在卡片行间分页，最多 8 页，并受累计字节限制。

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
