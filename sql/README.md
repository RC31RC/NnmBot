# PostgreSQL 初始化

`scripts/` 是本地代码生成、SQL 校验及离线资料核对工具，不纳入 Git 跟踪，也不是应用运行依赖；新检出仓库可能没有这些本地工具及其报告文件。

`init.sql` 是当前开发基线，业务对象显式位于 `nnmbot` schema。Hibernate 使用 `ddl-auto: validate`；应用不自动建表、改表、运行迁移或删除旧表。

## 开发库

已执行的市场图标、价格排行、WFSim 摘要和紫卡六单模板增量 01～04 已归入 `init.sql`。新库直接初始化排行命令及机器人能力权限，并安装七个最终模板场景。后续手工增量从 `01_*.sql` 编号。

本轮开发库已执行的增量 01～05 已归入 `init.sql`。空库核对了赏金、紫卡分析、科研、商城分类和宝库商人的 12 个最终模板场景，以及官方物品本地化表的三条宝库商品自维护记录，其中两条含礼包封面。下一批手工增量从 `01_*.sql` 编号。

已执行的仲裁命令、紫卡分析、订阅通知和图片布局增量 01～04 已归入 `init.sql`。空库核对了 67 个启用场景、两份退役仲裁草稿和命令关联配置。

已确认执行的赏金与沉沦之地模板、沉沦之地防御映射和 JM 目录共五个增量已归入 `init.sql`。临时库核对了 86 条命令模板和 40 条官方活动根记录；本轮社区种子无变更。

已确认执行的 01～05 与默认主题模板脚本已归并。Wiki 页名、重定向和搜索别名（含原有 Wiki 专用映射）统一归入 `community.sql`。术语列注释与 Material Design 3 默认场景归入 `init.sql`，紫卡模板包含等级候选和满级估算。

新增表结构、注释、系统数据、命令模板或社区资料时，在 `sql/` 根目录新增编号增量。已有库手工执行增量，确认后再归并；本次归并后从 `01_*.sql` 重新编号。

模板生成源位于 `sql/templates/material/`。修改源后按场景生成增量，例如
`python3 sql/templates/generate_pending.py --output sql/01_riven_analysis_template.sql --scene riven-analyse:primary`。生成器只写编号增量。

取得站方提供的 MediaWiki XML 导出后，可用 `python3 sql/wiki/generate_community_catalog.py --export <导出.xml或.xml.gz> --source '灰机 Warframe Wiki 授权导出' --output sql/01_community_wiki_catalog.sql` 生成对应增量，文件编号使用当前下一个空位。默认导入主命名空间，通过 `--namespace` 指定其他已核对的命名空间。导入器核对站点身份、解析重定向，并跳过已有查询键。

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
| `community.sql` | 可选社区种子与参考资料：社区别名、裂罅、88 个仲裁节点及仍缺少的官方模型自维护资料；不重播已经纳入 `init.sql` 的记录 |

空库先执行 **`init.sql`**；需要其余参考资料时，再手工执行 **`community.sql`**。旧仲裁补丁 `01_community_arbitration_system_localization.sql` 和 `02_community_arbitration_estimated_grades.sql` 已在开发库执行，其净效果分别并入 `community.sql` 的官方星球名称联查和估值等级 CASE，现已删除；已有库不重放这些初始化脚本。后续已有库增量从 `01_*.sql` 编号。官方资料仍通过审核流程导入；20 条楼层记录只是官方公告的固定楼层→奖池映射，不是本周随机结果，也不复制已采纳的官方掉落池。

需要补充其他参考资料时可执行 `community.sql`：只插入完全缺失的身份，不覆盖人工/官方记录，也不推进缓存版本。手工 SQL 不触发应用缓存刷新，请在应用启动前执行。可用 `python3 scripts/riven-analysis.py` 离线复核野猪样例，加 `--live` 查询 RivenLens 推荐和 WFSim 配装榜单。

`community.sql` 包含 313 组社区物品别名、43 条裂罅别名及组合、88 个 arbi.wf.wiki 仲裁节点（80 个近 180 天玩家数据估值、8 个无样本）、34 条其余自维护官方模型资料（17 条物品本地化、17 条首领代码簿）和 9 条来自参考词表的限域显示映射。网站已有的 16 个节点评级优先保留，S/A+/A/A-/B/C 依次映射为本项目 A/B/C/D/E/F；其余 64 个有估值节点按这 80 个节点的精华收益六分位推算，边界为 `459/563/614/694/781`（从低到高为 F/E/D/C/B/A），8 个无估值节点保持 `NULL`。推算等级是收益估值档位，不代表 arbi.wf.wiki 原始评级。17 条基础记录和火灾术语由 `init.sql` 写入，Wiki 专用页名由 `community.sql` 写入。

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
