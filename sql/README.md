# PostgreSQL 初始化

`scripts/` 是本地代码生成、SQL 校验及离线资料核对工具，不纳入 Git 跟踪，也不是应用运行依赖；新检出仓库可能没有这些本地工具及其报告文件。

`init.sql` 是当前开发基线，业务对象显式位于 `nnmbot` schema。Hibernate 使用 `ddl-auto: validate`；应用不自动建表、改表、运行迁移或删除旧表。

## 开发库

新库先按下文发布模板素材，再依次执行 [init.sql](init.sql) 和 [community.sql](community.sql)。已执行增量的开发库无需重跑基线。

### 2026-12-31 归并 01 至 09

- [init.sql](init.sql) 已包含资料查询、紫卡上传、娜塔喀萨补录、言录使用法和四套主题模板。[community.sql](community.sql) 已包含校正后的别名。
- PostgreSQL 17 空库与执行完 09 的基线核对过结构、注释、数据及序列。已执行的开发库无需重跑或清理 Redis。

### 2026-12-29 归并映射治理与缩略图 01～04

01 的 Vectis 临时映射已由 03 移除，当前直接查询官方武器目录。03 的类型、记录键及赋能候选约束归入表结构，17 类 228 条解析映射集中在社区基线。02 和 04 更新四套主题的大学习排版与小图展示位。已用两个独立 PostgreSQL 空库对比归并前后结构、358 张表的数据（忽略创建及更新时间）和 33 条序列。

### 2026-12-29 归并 01～07

已执行的 01、04、05、07 按末次生效内容合入四主题的 90 个命令场景，覆盖表头排版、竖卡、货币格式及熔城钢铁奖励。02、03 将击剑角色的持续效果、商店编码约束和 6 件新道具归入 `init.sql`。06 将熔城钢铁赏金的固定物品与四个赋能候选归入 `community.sql`，名称来自已采纳的官方资料。自定义模板可从顶层 `steelPathBonus` 读取固定物品、数量和随机赋能候选。已执行这批脚本的库不必重跑基线。

### 2026-12-27 归并 01～12

12 汇总了 01～11，已确认执行。本次按最终结果归并，移除这批编号脚本。

- `init.sql` 注册沉沦之地、言录使、玄骸武器三项补录及娜塔喀萨查询，按对应查询初始化机器人能力。新增 16 份模板，原位更新 49 份，涉及回廊、科研、阶段任务、活动奖励、大学习、签到、击剑商店、仲裁和高效仲裁。四套主题的仲裁卡片均保留生息精华图标。
- 群成员新增独立金币余额，初始为零。商店使用金币，新增虹吸针和追击令。新库不创建击剑积分收支规则。图标素材包括 `sql/templates/art/` 下的 `orokin-natahgasa.webp`、`nnm-points.webp` 和 `nnm-coins.webp`。
- `community.sql` 补入两项娜塔喀萨商品配图、三项阵营与集团语言键映射、95 个 Wiki 检索键及「大蜘蛛」「二蜘蛛」两个物品别名，保留「蜘蛛」。本批 Wiki 清单见 [已核对页名](wiki/verified_pages_20261227.tsv)，包括 68 个正式页名和 27 个其他检索名。
- 仲裁排期继续由实例独立刷新，评级通过定时任务写入 Redis。新库不创建旧人工评级表、数据集锁行或静态评级记录。

临时 PostgreSQL 空库对比了旧基线逐份执行 01～11、旧基线执行 12、新基线依次执行两份初始化脚本。三条路径的表结构、注释、33 条序列及 358 张表的数据一致，仅忽略创建和更新时间。包括 71 条命令、64 条机器人能力绑定和 368 份模板（348 份启用）。

可用以下只读查询核对 Wiki 检索名和物品别名。

```sql
SELECT chinese_text AS search_name, english_text AS page_title
FROM nnmbot.wf_community_term
WHERE term_group = 'wiki' AND chinese_text IN ('Brysko技能', '病毒伤害', '更新43', 'Racket')
ORDER BY chinese_text;

SELECT alias_name, target_name
FROM nnmbot.wf_community_alias
WHERE alias_name IN ('大蜘蛛', '二蜘蛛', '蜘蛛')
ORDER BY alias_name;
```

### 已归并的历史增量

已将 `01_subscription_weekly.sql`、`02_weekly_layout.sql`、`03_mission_alignment.sql` 和 `04_command_preferred_trigger.sql` 归入 `init.sql`。四套主题合计更新 108 份订阅、大学习及任务模板。命令的 `preferred_trigger` 为空时使用当前命令名称，非空时指定已配置的别名。

在 PostgreSQL 17 空库对比了归并前逐份执行增量和归并后直接初始化的结果。结构、注释和 34 条序列一致，359 张表的种子数据（含 67 条命令、352 份模板）除创建和更新时间外一致。已执行 01～04 的库无需重跑，下一批增量从 `01_*.sql` 开始。

上一轮 `01_mobile_cards.sql` 和 `02_subscription_cards.sql` 已归入 `init.sql`，覆盖四套主题的 108 份模板。PostgreSQL 18 空库对照通过，352 份模板除时间戳外所有字段一致。已执行两份增量的库无需重跑。

上一轮 01～06 已归并，已执行的库无需重跑。`init.sql` 包含四套主题的自适应布局、奸商到站倒计时、订阅卡片、管理导航、独立的商品走势命令和动态触发词示例。模板使用 `commandTrigger` 和 `commandUsage`，仅排行默认开启前置参数。`community.sql` 包含 WFSim 重击效率映射。

PostgreSQL 18 空库对照通过。359 张表的结构、注释和数据（忽略创建及更新时间）、34 条序列状态和 352 份模板均与逐项执行 01～06 后一致。

模板可以在根元素上用 `--nnm-card-width: 520px` 声明首选宽度（支持 320 至 1600 的整数像素值），用 `:root[data-nnm-layout]` 和 `:root[data-nnm-layout="compact"]` 定义扩宽和紧凑排版。

本轮 `01_compact_points_fencing.sql`、`02_fencing_templates.sql` 和 `03_rank_and_estimate.sql` 已归入 `init.sql`。成员保留余额、累计收支、签到天数、最近签到日期和最近 32 个积分操作摘要。击剑角色保存库存批次、战斗增益和最近 32 个操作摘要，使用本群长度排行索引。新库直接安装 16 件道具，不创建积分明细和购买流水表。群名片仅保存在实例内存。

四套主题各安装击剑指南、商店、背包和正负排行，同时更新紫卡市场估算标签。临时 PostgreSQL 18 对照原基线加增量与归并后的空库，359 张表的结构、注释及数据（忽略创建和更新时间）、34 条序列和 348 份模板一致。已执行上述增量的库无需重复执行。

`01_orokin_layout.sql` 和 `02_fencing_length_items.sql` 已归入 `init.sql`。晶庭更新回廊、普通裂隙、钢铁裂隙、九重天裂隙、金垃圾、银垃圾、紫卡市场和 Tenno 大学习共 8 份模板。击剑商店和购买快照支持增长、缩短两种效果，初始道具共 10 件。两种药水各 50 积分，每次增减 20 cm。临时 PostgreSQL 18 空库对照通过，361 张表的结构和数据（忽略创建及更新时间）、36 条序列状态及 332 份模板一致。

击剑通过群消息的 @ 提及识别成员。旧列注释中的“玩家编号”指内部角色主键 `bot_fencer.id`，供契约 `owner_id` 关联，增量执行后背包直接归属角色。聊天中购买和使用道具仍使用商店的道具编号。

智能体命令由独立 AstrBot 插件注册，无需执行原 01 脚本。

此前 02～05 已归入 `init.sql`。击剑包含角色、道具目录、背包、8 件初始道具、系统命令和管理权限，默认仅超级管理员可管理道具。领取角色即参与，建表时不再创建单次授权字段。同步更新四套主题的帮助和运行状态，以及晶庭的紫卡分析和 Tenno 大学习模板。临时 PostgreSQL 18 空库对照通过，归并前后 361 张表的结构和数据（忽略创建及更新时间）、36 条序列状态及 332 份模板一致。

晶庭紫卡分析的 `01_riven_dps_layout.sql` 和 `02_riven_weapon_card.sql` 已归入 `init.sql`。有 DPS 时，融合预览紧跟卡面，市场和 WFSim 分别按正负面分列。「适用武器」标题和列表共用一张卡片。临时 PostgreSQL 18 空库验证归并前后的结构、358 张表的数据（忽略创建和更新时间）、33 条序列和 332 份模板一致。

已归并上一轮 01～03。四套主题的紫卡分析、融合、WM、ZK 和晶庭分区标题归入 `init.sql`，WFSim 滑行暴击映射归入 `community.sql`。临时 PostgreSQL 18 空库对照通过，表结构、358 张表的数据（忽略创建和更新时间）、33 条序列及 332 份模板一致。

已归并前置参数、单图布局、商人奖励调整和言录使命令。排行默认启用前置参数，不注册单独的「紫卡」触发词。言录使继承大学习的初始机器人角色。晶庭使用 `orokin-acrithis.webp`、`orokin-weekly.webp` 和 `orokin-coda-tenet.webp`。归并前后 PostgreSQL 18 的结构、358 张表内容（忽略创建和更新时间）及 33 条序列一致。

已归并仪表盘菜单、熔城赏金、大学习和晶庭可读性调整。临时 PostgreSQL 18 验证归并前后结构、358 张表的数据（忽略创建及更新时间）和 33 条序列一致。

以下是上一轮归并记录。

- 01 已归入 `community.sql`。熔城赏金的等级和声望由 Java 提供，移除 8 条难度映射，保留后续资料的原主键。
- 03 已归入 `init.sql`。精简奥罗金晶庭页眉并更新四套主题的签到回执，共更新 79 份模板，保留绑定和启用状态。
- 02 对应的可选通知补偿表由 RDT 提供建表模板。NnmBot 默认初始化不创建这两张表，启用步骤见[接入说明](../README.md#quick-start)。
- 临时 PostgreSQL 18.4 空库对照通过。表结构、358 张表的种子数据（忽略创建与更新时间）、33 条序列和 328 份模板与旧基线依次执行 01、03 后一致。

此前 01～07 已归并。

- `init.sql` 更新 Twitch 掉宝映射约束、术语版本和 `wr`、`/wr` 的中文参数边界。大学习、裂隙、订阅菜单和签到共更新 34 份模板。签到直接使用最终的插画版，保留已有模板绑定和启用状态。
- `community.sql` 补入 12 条 Twitch 活动和奖励译名，以及 4,010 个 Wiki 查询键。原增量另含的 138 个键已在基线中。合计 8,623 个 Wiki 查询键，指向 5,743 个不同页名，仅用于检索，未覆盖全站。
- 临时 PostgreSQL 17 空库对照通过。表结构、358 张表的种子数据（忽略创建与更新时间）和 33 条序列与旧基线顺序执行 01～07 后一致。共 328 份命令模板，其中 308 份启用。

上一轮 01～03 已归并，已执行的开发库无需重放。

- `community.sql` 新增 15 条图片映射，包含赋能底座和 7 组 MOD 上下边框。
- `init.sql` 更新四套主题的遗物查询价格展示和 Tenno 大学习模板，保留原模板绑定和启用状态。
- 临时 PostgreSQL 17 空库对照通过。表结构、358 张表的种子数据（忽略创建与更新时间）、33 条序列与归并 01、02 后再执行 03 的结果一致，包含 328 份模板，其中 308 份启用。

上轮 01～03 已归并。市场杜卡德展示、排行遮罩和公共图片 URI 已进入初始化基线。

- `init.sql` 合并回廊与灵化轮换，保留「钢铁回廊」别名，新增「Tenno大学习 / 大学习」及能力角色关联。四套主题直接安装合并回廊、含 1999 日历的每周奖励、沉沦之地、玄骸武器和显示空战枪类别的紫卡分析模板。映射约束新增 `riven-stat-type` 作用域，语言表新增仅覆盖启用记录的 `lower(bkey)` 索引。
- `community.sql` 将双衍王境徽记关联到合并后的回廊，保留原灵化的官方资源路径映射，补入 `bubonico` 的霰弹枪系数类别映射。
- 上轮 01～05 的 PostgreSQL 18 空库对照验证通过。表结构、358 张表的种子数据（忽略创建与更新时间）、33 条序列和 328 份模板的 ID、绑定、启用状态及 HTML 均与旧基线依次执行五份增量一致。

两份 01（性能监控、紫卡融合卡型与命令用法）和 02（命令说明卡）已归入 `init.sql`。临时 PostgreSQL 空库核对了 358 张表的种子数据及 33 条序列，与旧基线依次执行三份增量的结果一致，包含 328 份命令模板。

已确认执行的商品走势图例增量 01 已归入 `init.sql`。四套主题直接初始化均价与中位参考图例。临时 PostgreSQL 空库与旧基线执行 01 的结果一致，已核对 358 张表、33 条序列和四份走势模板。

本轮已确认执行的 01～06 已归并。`init.sql` 更新 72 个内置模板场景，四套主题各更新 18 个，包括紫卡融合、长标签换行以及紫卡市场和分析。`community.sql` 新增 94 条紫卡查询简称及组合。临时 PostgreSQL 空库核对了 358 张表、33 条序列、324 份模板和 137 条紫卡别名，与逐份执行增量的结果一致。下一批增量从 `01_*.sql` 编号。

已确认执行的晶庭徽记、赏金与商人排版、命令页眉、紫卡融合和词条类别增量 01～05 已归并。`init.sql` 为四套主题各安装 76 个启用模板，并登记 `riven-attribute-tag` 作用域。`community.sql` 补入 4 条市场词条与官方类别的关联。临时 PostgreSQL 空库与逐份执行增量的结果一致，已核对表结构、358 张表的种子数据、324 条模板和 33 条序列。新一批增量从 `01_*.sql` 编号。

已确认执行的排行分类徽记、命令卡片素材、赏金等级和紫卡市场排版增量 01～03 已归入 `init.sql`。四套主题各安装 75 个最终版启用模板，内嵌素材随模板写入。临时 PostgreSQL 空库与旧基线依次执行增量的结果一致，已核对表结构、320 条模板、358 张表的种子数据和 33 条序列。下一批手工增量从 `01_*.sql` 编号。

已确认执行的 01、02、06、07 已归并。`init.sql` 更新四套主题的扎里曼赏金模板。
`community.sql` 初始化五档钢铁敌方等级，新增 227 条 Wiki 检索词并修正 31 条旧的同名自映射，保留人工指定的目标。
临时 PostgreSQL 空库与旧基线依次执行增量的结果一致，已核对表结构、358 张表的数据、33 条序列和 320 条模板。下一批手工增量从 `01_*.sql` 编号。

已确认执行的 01～05 已归并。
`init.sql` 直接写入四套主题的命令徽记和市场商品标题布局，并初始化「紫卡融合」命令、`rh` 触发词、机器人能力关联以及四份用法模板。「普通回廊」触发词已在原基线，无需新增记录。
`community.sql` 新增 43 条命令徽记映射，更新 5 条。临时 PostgreSQL 空库核对了表结构、320 条模板（300 条启用）、社区种子及序列，结果与依次执行增量一致。下一批手工增量从 `01_*.sql` 编号。

已确认执行的命令卡片和游戏徽记增量 01～02 已归并。`init.sql` 写入 86 个更新场景，`community.sql` 增加 26 条命令和排行分类徽记映射。临时 PostgreSQL 空库验证了结构、316 条模板、社区种子和序列与逐份执行增量的结果一致。下一批手工增量从 `01_*.sql` 编号。

已确认执行的市场排行和奥罗金晶庭增量 01～02 已归入 `init.sql`。新库直接安装四套主题，包含更新后的排行场景及奥罗金晶庭的 74 个场景。临时 PostgreSQL 空库核对了结构、316 条模板的主键、场景、启用状态和 HTML，以及主题和模板序列。下一批手工增量从 `01_*.sql` 编号。

已确认执行的钢铁奖励与卡片对齐、列表序号、命令卡片和 Wiki 目录增量 01～04 已归并。`init.sql` 初始化三套主题的 222 个更新场景和紫卡排行别名。`community.sql` 初始化 18 条命令标题图标映射、现金等三条文本图标和 384 条 Wiki 词条。临时 PostgreSQL 空库比对了表结构、全部 242 条模板的 ID、绑定和 HTML、别名及社区种子。

已确认执行的裂隙可读性、世界状态主题和紧凑卡片增量 01～03 已归并。`init.sql` 直接初始化三套主题、最终模板与官网现金图标，并在表定义中登记赏金难度作用域。`community.sql` 初始化熔城四档普通和钢铁的 8 条等级、声望映射。临时 PostgreSQL 对照了逐条执行增量和独立空库初始化的表结构、242 条模板的 HTML 与绑定，以及社区解析映射。下一批手工增量从 `01_*.sql` 编号。

已确认执行的 01～07 已归并。`init.sql` 初始化翻译用法、熔城赏金命令及能力角色，并写入 Material Design 3 与 Apple 两套最终模板。新库的 Tau 节点和护送车队任务类型由已采纳的 NNM 官方星图和任务类型表提供。`community.sql` 初始化熔城奖池、三个据点和裂隙纪元配图的 9 条映射。临时 PostgreSQL 空库与逐个执行增量的基线核对了表结构、种子业务数据和 168 条模板的 HTML、场景绑定及启用状态。

本轮已执行的 01～05 已归入 `init.sql`，包括 Twitch 掉宝命令与默认模板、12 个 Tau 节点及护送车队任务类型、紫卡分析和命令列表模板，以及遗物待确认掉落和紫卡融合配方字段。临时 PostgreSQL 空库验证了结构、命令、别名、能力角色、92 条模板及 Tau 种子与旧基线执行增量后的结果一致。下一批手工增量从 `01_*.sql` 编号。

已确认执行的 01～03 已归并。`init.sql` 建立回廊轮换表、补齐两条沉沦之地解析资料，并更新 71 个默认模板场景；`community.sql` 初始化普通回廊 11 周、钢铁之路 9 周。临时 PostgreSQL 空库与旧基线逐条执行增量后的表结构、轮换资料、活动资料和全部模板一致。

批量查价、卡片用法和赏金排版的已执行增量 01～04 已归入 `init.sql`。空库与依次执行增量的数据库核对了 71 个启用的默认模板、查价别名和能力角色关联。

已确认执行的 01～06 已归并。紫卡市场评级展示、默认卡片字号与留白、紫卡热门词条与融合预览、赏金奖励排版写入 `init.sql` 的默认模板种子。市场别名「传说核心」写入 `community.sql`。已通过空库对照验证 69 个启用的默认场景及社区别名，已执行脚本已清理。

已执行的市场图标、价格排行、WFSim 摘要和紫卡六单模板增量 01～04 已归入 `init.sql`。新库直接初始化排行命令及机器人能力权限，并安装七个最终模板场景。后续手工增量从 `01_*.sql` 编号。

本轮开发库已执行的增量 01～05 已归入 `init.sql`。空库核对了赏金、紫卡分析、科研、商城分类和宝库商人的 12 个最终模板场景，以及官方物品本地化表的三条宝库商品自维护记录，其中两条含礼包封面。下一批手工增量从 `01_*.sql` 编号。

已执行的仲裁命令、紫卡分析、订阅通知和图片布局增量 01～04 已归入 `init.sql`。空库核对了 67 个启用场景、两份退役仲裁草稿和命令关联配置。

已确认执行的赏金与沉沦之地模板、沉沦之地防御映射和 JM 目录共五个增量已归入 `init.sql`。临时库核对了 86 条命令模板和 40 条官方活动根记录；本轮社区种子无变更。

已确认执行的 01～05 与默认主题模板脚本已归并。Wiki 页名、重定向和搜索别名（含原有 Wiki 专用映射）统一归入 `community.sql`。术语列注释与 Material Design 3 默认场景归入 `init.sql`，紫卡模板包含等级候选和满级估算。

新增表结构、注释、系统数据、命令模板或社区资料时，在 `sql/` 根目录新增编号增量。已有库手工执行增量，确认后再归并；本次归并后从 `01_*.sql` 重新编号。

模板生成源位于 `sql/templates/` 的 `material/`、`apple/`、`worldstate/` 和 `orokin/`。
生成默认主题增量时指定 `--scene riven-analyse:primary`，刷新奥罗金晶庭内置模板时指定 `--theme orokin --refresh-defaults`。
`--output` 使用 `sql/` 下一个可用编号，例如 `sql/02_worldstate_theme.sql`。生成器只写编号增量。

取得站方提供的 MediaWiki XML 导出后，可用 `python3 sql/wiki/generate_community_catalog.py --export <导出.xml或.xml.gz> --source '灰机 Warframe Wiki 授权导出' --output sql/01_community_wiki_catalog.sql` 生成对应增量，文件编号使用当前下一个空位。默认导入主命名空间，通过 `--namespace` 指定其他已核对的命名空间。导入器核对站点身份、解析重定向，并跳过已有查询键。

补查缺失词条时，可用灰机的主命名空间全量页名与重定向清单对照当前已收录目录。站方提供分类导出时，可分批把 XML 交给同一个导入器解析重定向链。站内公开词典或分类索引可作为已核对的小批补充来源，整理成 TSV 后用 `--inventory` 导入。[MediaWiki 导出说明](https://www.mediawiki.org/wiki/Help:Export) · [页名分页接口](https://www.mediawiki.org/wiki/API:Allpages)

新库运行 `init.sql` 建立结构及系统固定数据；社区资料通常在运行时由管理端录入。`community.sql` 仅用于新库需要一次性导入本轮已核对的参考业务数据时手工执行，不是运行时同步前提。
`init.sql` 包含管理员通知表及权限、官方审核批次状态、命令 HTML 模板、无参数命令说明模板、按武器聚合的紫卡周成交模板及沉沦之地楼层映射表；关联命令由插件代码声明，不建立关联表。空库由开发者手工执行一次 `init.sql`，之后由 Hibernate `ddl-auto: validate` 校验；应用不会自动建表、改表或执行 SQL。

开发库已执行的 JM 章节目录、使用说明和群聊主题增量 01～03 已归入 `init.sql`。默认主题、模板场景和群组绑定由初始化脚本建立。后续手工增量从 01 编号。

已执行的 Prime 宝库货币配图与群组绑定补丁 01～02 已归并。`community.sql` 初始化阿耶精华和御品阿耶精华配图，`init.sql` 建立真实群标识、机器人授权约束和成员字段。后续手工增量从 01 编号。

已在开发库执行的订阅模板、世界状态定义和别名补丁 01～04 已归并。表结构、系统模板及官方模型自维护定义在 `init.sql`，解析映射和玩法术语在 `community.sql`。

上一批沉沦之地、平原赏金、隔离库与日历增量 01～03 已归入两份初始化脚本。官方模型自维护定义在 `init.sql`，隔离库步骤、奖池和日历图标解析映射在 `community.sql`。

本轮已执行的平原配图、社区解析映射和嵌套菜单调整 01～03 已归并。`init.sql` 建立解析映射表和数据集锁，并初始化菜单顺序；`community.sql` 补充配图映射和玩法术语。后续手工增量从 01 编号。

已执行的菜单图标和状态卡片排版补丁 01～02 已归入 `init.sql`，下次手工增量从 01 编号。

本轮世界数据命令收敛的净效果已归入 `init.sql`，已执行的 `02_align_warframe_world_commands.sql` 已删除。退役静态资料命令及其模板在初始化基线中已经移除，商城分类、社区活动、赤毒任务、钢铁侵袭和玄骸武器命令直接由基线建立。

开发库已执行的 03～09 已归入 `init.sql` 并清理。新库直接初始化玄骸拍卖及默认能力角色关联、商品和紫卡走势入口、15 条 WFSim 词条映射、独立融合数据集和 22 条配方。旧的紫卡分析、紫卡走势和商品走势模板保留为停用草稿，默认投递使用 Material Design 3 模板。普通商品实时查询成交统计，紫卡低价区日参考价和热门榜缓存于 Redis。后续手工增量从 `01_*.sql` 编号，已有库无需重放初始化脚本。

开发库已执行的命令帮助与群组模型调整 01～03 已归入 `init.sql`。初始化结构已移除 `bot_command.show_in_help`、`bot_robot_role.code`、`bot_group.code`、`bot_group_member.kook_id` 和 `bot_group_member.display_name`。逻辑群组主键及群组机器人关联主键使用整数类型。

开发库已执行的群成员状态及订阅清理 01～02 已归入 `init.sql`。基线已移除 `bot_group_member.qq_official_present`、`bot_group_member.onebot_present` 和 `wf_group_watch_rule.matched_events_json`，并保留 `member_openid` 关于 AppID 归属与解绑清理的字段注释。群成员的启用状态由 `enabled` 表达，订阅事件去重由当前进程维护。已有库无需重放初始化脚本，下次手工增量从 `01_*.sql` 开始。

较早的 01～04 手工修复已在开发库执行，临时脚本已清除。`01_drop_foreign_key_constraints.sql` 也已在现有开发库执行并删除；其净效果体现在初始化基线中：不再种入已退役的 `conclave` 命令及 `warframe:community:sync` 权限。后续增量脚本从 `01_*.sql` 重新编号；现有库不要重放 `init.sql`。

开发库已执行 `01_remove_retired_bot_commands.sql`，其净效果已归入 `init.sql`。新库直接使用现行命令及关联种子，`riven-market` 仍是 `market-riven` 的触发词。已有关联 HTML 在开发库清理时转为未分配草稿。

数据段为普通 INSERT，可使用 psql、DataGrip、DBeaver 或 JDBC 脚本执行器。不要仅选中半条 INSERT。需要转换新的 PostgreSQL dump 时使用 `scripts/database/convert-postgres-copy-init.cjs`；不要用字符串替换处理 COPY 协议。

每张表和每个字段写明 COMMENT，约束/索引上方说明业务目的。官方模型和所有生成式关系表使用 `wf_official_*`，社区人工资料使用 `wf_community_*`。来源类别与维护状态分开，官方自维护记录仍在官方模型表中。

`init.sql` 不声明表级外键；群组关联的级联删除由业务事务负责。官方批次失败重试期限及对象回收标记均已归入 `init.sql`，其原临时脚本不再保留。

已执行的 02～06 手工增量已归入 `init.sql`，包括货币配图、促销和紫卡周成交模板、头像和名片背景字段、系统用户 QQ 号及命令成员记录开关。新库使用 `init.sql`，已有库无需补跑。后续手工增量从 `01_*.sql` 编号。

个人中心展示由用户管理配置的 QQ 号。头像与名片背景使用受后端校验的图片 Data URL，存储在 `sys_user` 的文本字段中。

## 本轮参考资料初始化

旧的缓存版本升级已合并进 `init.sql`，对应的临时脚本已删除。版本只随应用业务写事务递增，
用于缓存代际及 MQ 通知排序；应用不轮询数据库版本，不主动发现手工 SQL 改动。
MQ 通知失败只记录日志；其他实例等待缓存正常过期、淘汰或重启后再加载。

| 文件 | 职责 |
| --- | --- |
| `init.sql` | 完整表结构、系统固定数据，以及已执行脚本归并后的结构变更：17 条完整自维护外观/物品资料（14 皮肤、2 自定义、1 杂项）、20 条深层楼层映射、1 条突击火灾术语 |
| `community.sql` | 社区检索名、物品别名、裂罅资料、解析映射及仍缺少的官方模型自维护资料 |

空库先执行 **`init.sql`**，再执行 **`community.sql`**。已有库只执行尚未应用的编号增量。官方资料仍通过审核流程导入。20 条楼层记录仅表示固定楼层到奖池的映射，本周实际奖励需另行确认。

需要补充其他参考资料时可执行 `community.sql`：只插入完全缺失的身份，不覆盖人工/官方记录，也不推进缓存版本。手工 SQL 不触发应用缓存刷新，请在应用启动前执行。可用 `python3 scripts/riven-analysis.py` 离线复核野猪样例，加 `--live` 查询 RivenLens 推荐和 WFSim 配装榜单。

开发库已执行的 01～04 已归并。仲裁、高效仲裁和市场订单的三份主场景模板进入 `init.sql`，鱼类、玩法、机制和地点的 243 条 Wiki 检索映射进入 `community.sql`。后续增量从 `01_*.sql` 重新编号。

两份脚本执行完成后，社区资料包含 316 条物品别名、8,718 个 Wiki 检索键、137 条裂罅别名、22 条裂罅融合配方及 247 条解析映射。`community.sql` 还补充 17 条物品本地化及 17 条首领代码簿记录。

归并后的结构化数据及来源校验摘要在 `scripts/database/data/warframe-reference-*.json`，源数据许可证
与种子放在同一目录。先阅读 [参考数据核对说明](../scripts/database/data/参考数据核对说明.md)：其中解释选取的来源与未导入原因；后续逐条技术处置见 [参考资料后续处理](../scripts/database/data/参考资料后续处理.md)。候选仍按候选保留，不冒充已确认的唯一身份，也不代表所有参考功能已移植。“未导入”不等于“无效”。机器 JSON 保留用于来源追溯和自动校验。

`python3 scripts/database/generate-reference-seed.py` 可离线重生成 `community.sql` 中的参考种子和中文核对说明，**只读取 `init.sql` 中的基线身份以免重复，不写入 `init.sql`，不自动生成或覆盖编号脚本**，也不覆盖 community 中独立维护的原有裂罅组合。
生成过程不依赖参考目录、不联网、不连接数据库；重新核对来源时同时传入 `--datasource`、`--reference`、`--official`。
编码无效、身份未确认及语义存在冲突的条目不自动写入业务表。

本轮 71 项用途核对见 [参考词条使用场景核对](../scripts/database/data/参考词条使用场景核对.md)：读取 JS 参考项目与 NyxBot 实际调用链，保留源码路径和摘要；不把英文同名、展示短码、旧半括号格式键当成游戏对象身份。
重新核对用途可运行 `python3 scripts/database/audit-reference-usage.py --datasource <DataSource根目录> --reference <warframe-info-api根目录> --nyx <NyxBot根目录> --official <官方成品data/latest>`；用途报告更新后再重新生成参考种子。

[未匹配译名分组说明](../scripts/database/data/未匹配译名分组说明.md) 进一步复核 4,281 条初次未匹配译名：在完整数据树中，2,219 条找到带身份的精确名称候选、10 条只有文本投影候选、2,052 条没有精确候选。其中 2,052 条又按同中文、数量／括号限定、Archwing 展示标记和模糊名称继续分组；候选不代表运行时已经支持，也不会自动生成自维护记录。逐条源路径、身份线索和参考源码字面量位置保存在 `warframe-unmatched-translations.json`。
可用 `python3 scripts/database/audit-unmatched-translations.py --datasource <DataSource根目录> --official <官方成品data/latest> --reference <warframe-info-api根目录> --nyx <NyxBot根目录>` 重做这一离线分组。

可用 `python3 scripts/database/resolve-reference-audit.py --references <参考项目共同目录> --official <官方成品data/latest>` 复核结构化来源的覆盖及旧译名的逐条处置。此脚本只生成离线报告，不连接数据库，不生成主表或改写编号 SQL。

资料对应的当前命令、确认及保留边界，以及正式 diff 的身份规则见 [资料与命令对应及 diff 规则](../scripts/database/data/资料与命令对应及diff规则.md)。

## 社区解析映射

物品别名保存通用搜索称呼，术语表的 wiki 分组保存专用页名映射。解析映射按作用域保存外部原值和官方业务键，也承载已经核实的分组索引与显示补充。`init.sql` 初始化突击条件及通用现金、白金和杜卡特配图，`community.sql` 补充地区配图和其余参考映射。

## 模板与社区图片

应用只读取 VaultS3。内置原图放在 `sql/templates/art/`，排行轮廓放在 `sql/templates/ranking-art/`，两个目录只供离线发布和生成模板。官方图片按原有索引解析。公共配图沿用 `worldstate-image` 映射，目标填写发布命令打印的完整相对 URI，保留 `?v=` 版本。模板按类别选择排行徽记。主题上传图独立使用主题 ID 和 UUID。

在仓库根目录运行以下命令。脚本优先读取 `NNM_VAULTS3_*` 环境变量，其次读取本机 `config/application.yml` 的 `storage` 配置。目标桶需要已存在。首次初始化先发布内置图，再按顺序执行 SQL。更换素材时发布新版本并更新相应映射或模板。

```sh
uv run sql/templates/publish_assets.py --publish
uv run sql/templates/publish_assets.py --export "$HOME/Backups/nnm-images.zip"
# 在目标环境恢复受信任的备份
uv run sql/templates/publish_assets.py --restore "$HOME/Backups/nnm-images.zip"
```

导出只包括 `bot/template-assets/` 下的当前图片，包含各主题上传图。ZIP 保存对象键、类型和 SHA-256 清单，不含凭据。导入先校验整包，再逐项回读核对，已有同名异内容的对象会中止导入。迁移期间暂停图片与模板编辑，同时备份并恢复 PostgreSQL，保留主题 ID、映射和 HTML。论坛附件、官方快照等其他对象需要另行随桶迁移。

## 商人轮换与沉沦之地

开发库已执行的沉沦之地奖池归并和商人轮换补丁 01～02 已归入 `init.sql`。它包含两组普通难度的自维护掉落池、楼层映射及写入锁、命令名称与别名。商人商品从既有官方 Vendor 查询，旧终幕信条和钢铁轮换社区表已退役。后续手工增量从 01 重新编号。

## 本轮后续核对

已执行的 02 曾纠正旧皮肤表归属、补齐完整业务定义，未改动 OFFICIAL 行。它不再作为新库的补丁，新库由 `init.sql` 直接建立最终正确的业务资料；其他旧库需单独核查数据，不重放本仓库已删除的补丁。

仍未证明业务身份的普通译名和旧敌人资料见 [本轮结果与待裁定事项](../scripts/database/data/参考资料待裁定事项.md)。
不能把“有同名候选”或旧清单为空解释成全量核对已经完成。

可用 `python3 scripts/database/triage-reference-translations.py` 从带来源指纹的审核结果重生成两份 CSV 和摘要。

## 验证

```sh
python3 scripts/database/resolve-reference-audit.test.py
python3 scripts/database/triage-reference-translations.test.py
node scripts/database/verify-reference-customs-sql.cjs
node scripts/database/verify-reference-seed-sql.cjs
node scripts/database/verify-warframe-sql.cjs --hibernate
node scripts/database/verify-dataset-cache-sql.cjs
node scripts/database/verify-reference-seed-sql.cjs
node scripts/database/verify-bounty-sql.cjs
node scripts/database/verify-worldstate-command-sql.cjs
node scripts/database/verify-bot-reply-routing.cjs
node scripts/database/verify-group-cascade.cjs
```

检查器在临时 PostgreSQL 中验证当前初始化基线；只创建临时 cluster/database，结束后清理，不读取应用数据库连接。可用 `PG_BIN` 指定二进制目录。Hibernate 检查只启动映射，不启动应用、Redis 或业务任务。

初始化包含当前命令、菜单、权限及 HTML 模板，但不作为运行时已导入官方数据或实机发送的证明。模板读取 VO 的字段，数据库只保存 HTML 和 URL/占位符，不保存图片二进制。附件由 VaultS3 管理；对象引用和生命周期见对应论坛服务。

SQL 检查夹具放在 `src/test/resources`，不放入业务代码。表数量和测试结果读取当前检查输出，不保存历史验收计数。

### 社区周轮换补录

[init.sql](init.sql) 已包含娜塔喀萨文字补录命令和模板。沉沦之地批量预览沿用已有命令，无需改表。
