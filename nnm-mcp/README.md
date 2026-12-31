# NnmBot 的 MCP 工具与命令授权

在群里发 `wm 刀哥`，由具备市场命令能力的机器人处理。发 `nnm 查一下刀哥的价格`，由 AstrBot 接收，NnmBot 通过 MCP 返回结构化结果，AstrBot 回复一次。两个入口可以复用同一插件。给 OneBot 上的智能体开放市场和裂缝查询，无需给普通 OneBot 实例分配这些命令，也不改变 QQ 官方机器人原有的分工。

## 一条查询怎么执行

| 阶段 | 普通机器人 | NNM Agent |
| --- | --- | --- |
| 接收 | Java 连接接收事件，匹配触发词、别名和参数 | AstrBot 插件每条群消息都要求 `nnm` 前缀，读取真实平台事件 |
| 选路 | 根据实例能力、群绑定、连接所有权和跨渠道协调选择回复者 | Java 校验服务凭据、群绑定和原消息，签发限时令牌，按原命令策略过滤目录 |
| 选命令 | 匹配到已注册的 Plugin | Python 给模型少量候选工具，Java 将获准的工具名映射到固定命令或维护动作 |
| 执行 | `CommandDispatcher.dispatch` | 查询、补录和确认后的订阅使用 `CommandDispatcher.executeTool`，无需 Java 持有该渠道连接 |
| 返回 | 走原有图片、消息、按钮和发送逻辑 | 返回文字、链接和展示对象数据，模型据此回答，不派发中间群消息 |

例如 `nnm 现在有哪些钢铁裂缝` 会涉及 `steel-fissures`。可以按下列顺序设断点。

1. [AgentMcpController](src/main/java/com/nnm/bot/mcp/controller/AgentMcpController.java) 校验回环请求和凭据。[AgentServiceImpl.openSession](src/main/java/com/nnm/bot/mcp/service/impl/AgentServiceImpl.java) 从平台、机器人、群、发送者标识和原始消息建立单轮委托。发送者可以只有 OpenID，成员账号按需使用。令牌由插件持有，模型不能选择账号、用户或权限。
2. [AgentTool](src/main/java/com/nnm/bot/mcp/constant/AgentTool.java) 枚举定义名称、业务分组和参数。注册上限为 60 个公开查询、本人订阅列表、订阅与退订、6 个维护动作。另有紫卡核验专用的上传工具。10 种资料查询共用 `catalog` 的 type 参数，`wiki` 仅返回页面信息。新 Plugin 不自动开放。
3. `listTools` 由 Java 按本人本次可用范围生成目录。AstrBot 按业务类别展示，方便查找并减少模型上下文，不自行计算群权限或扣费。相同命令策略在一次列举中只预检一次。Python 的 `search_tools` 在已获准的公开查询中检索，最多向模型同时提供 5 个业务候选和 1 个检索入口。目录里有一项，只代表本轮允许尝试，余额、冷却及数据时效在执行时判断。
4. `invoke` 再查工具分组，校验参数和单轮预算。[AgentCommandExecutor](src/main/java/com/nnm/bot/mcp/service/impl/AgentCommandExecutor.java) 根据已登记的命令取得插件，构造独立的 `MCP` 子调用。Java 创建来源标记，禁止通过文本、请求字段或结构化入参冒充。无参工具传空对象，结构化输入按类型校验，文本参数只交给已选插件解析。
5. [CommandDispatcher](../nnm-core/src/main/java/com/nnm/bot/core/plugin/execution/CommandDispatcher.java) 和 [CommandExecutionPipeline](../nnm-core/src/main/java/com/nnm/bot/core/plugin/execution/CommandExecutionPipeline.java) 复核命令、群来源与用户权限，沿用冷却、回执、事务和积分处理。[SteelFissuresPlugin](../nnm-warframe/src/main/java/com/nnm/bot/warframe/plugin/runtime/worldstate/SteelFissuresPlugin.java) 读取原有的世界状态数据。结果在资源释放前取出，Python 读取 `result.structuredContent`，拒绝信息直接返回用户。
6. 四项补录和普通机器人共用 Plugin。三项刷新只检查已发布的快照，直接调用受管业务 Service。两类操作均要求后台维护权限，AstrBot 只依据用户本条明示请求发起，不开放通用命令执行、SQL 或任意 URL 抓取。

### 工具描述与并行执行

- `AgentTool` 复用静态参数结构。`definition` 把本次授权后的有效命令信息放在 `_meta.nnm`，包括指南名 `skill`、底层命令 `command`、至多 12 个触发词 `triggers`、普通命令用法 `usage`、费用 `costPoints`、冷却秒数 `cooldownSeconds`、公开查询标记 `publicQuery` 和确认标记 `requiresConfirmation`。资料工具共享命令触发词，各自提供带分类的可复制用法。目录不跨身份缓存，执行时仍按原命令复核。
- `AgentServiceImpl.commandUsage` 使用有效触发词和 Plugin 的 `resultUsage` 生成帮助，未提供示例的普通命令保留触发词。资料工具使用本群触发词和分类，例如「资料 战甲 小丑」。例如「遗物 古纪 M9」可以通过 `tools/list` 解释，无需执行 `tools/call`。目录仅反映本轮 MCP 可见能力，普通群命令仍由原机器人分工派发。
- Python 插件只同时提交不同命令、免费且无冷却的两项独立公开查询。Java 的 `AgentTurn` 以每轮两个许可限制公开查询，个人与维护操作独占两个许可。同一编号或不同编号同参的重试等待已登记的回执，不额外占用执行许可或预算。预算预留和明确拒绝后的归还在同轮内同步。
- `AgentCommandExecutor` 输出走势数据时省略图像，世界状态保留原条目，去除重复展示列表。此处只缩小传输内容，原命令仍可生成图片。插件的 `details` 只控制模型看到的已取得数据，不属于 Java 参数。
- 公开攻略检索由 AstrBot 插件独立管理，默认关闭。模型能先查网再补查公开游戏资料，也能从已授权的资料继续查网。检索阶段的 MCP 子集只含本轮获准、免费、无需确认的公开查询，包含可用的世界状态、行情和装备资料。卖家身份、逐单明细和个人账户信息不参与搜索拟词。复用同一轮次与调用预算，网页内容不会进入 Java 解析器或修改数据库。`AgentTurn.advertiseFreeQuery` 记录本轮已声明免费的查询，若执行时变为收费，`reserveBudget` 拒绝执行。最终总结没有执行入口。参见 [插件配置与用量示例](../../astrbot_plugin_nnm_agent/README.md)。
- `arbitration` 允许传空对象查看原列表，也可用 `{"query":"木星 中断"}` 复用普通仲裁命令的过滤。匹配行有统计时，`essenceAmount` 为每小时生息精华中位数，`upperQuartileAmount` 为上四分位数，`sampleCount` 为样本数。无样本时不能将缺失值解释为零收益。

### 遗物正查与反查

`relics` 只传 `query`，例如 `{"query":"小丑"}`。保留玩家原称和部件限定，Java 复用遗物命令查受管别名和同一条奖励记录。一次反查覆盖一页部件，无需逐个部件调用或先翻译战甲名。

- 反查读取 `blocks[].data.target` 和 `parts[].rewardName`，每组的 `relics[]` 包含 `relicName`、`rarity` 和已知的 `vaulted`。目标是检索词，具体装备版本以命中的奖励为准。同一遗物可以属于多个部件。
- `{"query":"后纪 M5"}` 查单枚遗物的 `items[]`，保留精炼、奖励和地点。只有需要概率或地点时再查编号。缺少入库标记不能证明当前可刷。
- 需要翻页才在原查询末尾追加页码。沿用原命令的权限、积分与同轮去重。

### 市场多候选

模型提交玩家原词和真实筛选条件即可。Java 用现有别名和官方名称快照解析，再按商品或拍卖目录复核。比如 `嗜血猫印记` 查询对应同伴印记，`猫印记` 列出库娃候选，`猫` 仍是战甲别名。`充佩` 纠正到 `充沛` 后仍可能有多个商品。紫卡的 `波波枪` 和经官方父路径确认的赤毒变体可指向同一个 Nukor 挂牌族。模型无需维护错字表、猜测商品键或逐个查询候选价格。

需要唯一目标的公开查询可以返回 `INTERACTION`。例如 `market` 查询 PC 上的充沛卖单时，回执省略正文块后如下。

```json
{
  "status": "INTERACTION",
  "message": "匹配到多个结果，请选择要查询的物品。",
  "choices": [
    {"label": "赋能·充沛", "query": "arcane_energize pc sell"},
    {"label": "充沛射击", "query": "energizing_shot pc sell"}
  ]
}
```

[AgentCommandResultMapper](src/main/java/com/nnm/bot/mcp/mapper/AgentCommandResultMapper.java) 从原命令的 `ReplyBlock.Navigation` 读取当页同命令、必选、只有一个 `QUERY` 参数的按钮。按参数去重保序，保留同名不同参数的项。仅挂单、商品走势、文字批量查价、紫卡与玄骸拍卖、紫卡走势、融合和遗物反查开放这一投影。翻页、跨命令导航、执行凭据和写操作不进入 `choices`。接入新类型时应同时核对 `AgentTool.supportsChoice`、插件筛选字段和两端测试。

`query` 是原按钮的业务参数，不含群命令触发词。AstrBot 1.28.0 与这一版 MCP 需一起更新。插件保存参数，模型只读上轮查询与候选名称。玩家说 `nnm 第一个，满级的` 时，模型可选本地 `select_choice(index=1, maxLevel=true)`。插件取出第一个商品标识，保留 PC 和 SELL，向原 `market` 提交结构化参数。其余七种文本工具原样复用 `query`，用户明确要求改筛选时只改相关选项。`select_choice` 不在 Java 工具目录里，也不增加一次业务调用。问题涉及其他物品、资料或攻略时可独立查询。

候选在同一成员和群会话的短期内存里最多保留 5 分钟，续查必须重新获得当轮委托。混合查询取最早的失效时间，报价仍最多保留 20 秒。每次都由原命令链处理权限、冷却、积分和幂等。`INTERACTION` 为正常回执，`isError` 为假，不扣积分或发奖励。没有 `choices` 的说明、重复订阅和待确认操作不能按序号执行。真正拒绝时返回 `REJECTED`。列表、Wiki 链接或多个部件本身就是所求内容时，仍按成功查询结算。

### 玩家别名、物品资料与 Wiki

群聊的 `wm 卖家 pc 小丑P头 2` 与 MCP 的 `market({"itemInput":"小丑P头","filter":"SELL","platform":"pc","page":2})` 都得到 `WarframeMarketCommandDTO`。群聊由市场插件解析整串文字，MCP 由 `AgentServiceImpl.marketInput` 校验并绑定字段。两者随后进入同一插件选择商品。不要把卖家、平台或页码拼进 `itemInput`。使用 `query` 的工具（如 `market-riven`、`relics`）沿用对应插件的文本解析，传命令后面的内容即可。

查价格时，`market` 直接接收玩家原称。例如输入“刀哥”，[市场匹配](../nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/service/market/impl/WarframeMarketItemMatcherImpl.java)会结合社区别名与当前商品目录确定交易对象。调用方按实际返回的商品和规格报价格。不要为每次询价增加一次实体解析。保留玩家指定的版本和部件。例如 `小丑P头` 查头部蓝图，`小丑` 查套装。普通商品不存在时不要用其他武器的价格替代。紫卡市场支持传具体变体，Java 核对武器族与当轮挂牌目录后才查单。

已知类别时，直接向对应工具传玩家原称。不必额外调用 `RESOLVE_ENTITY`。例如 `catalog({"type":"GET_WARFRAME","keyword":"小丑"})` 查 Mirage，`catalog({"type":"GET_BLUEPRINT","keyword":"小丑系统"})` 只查系统材料，`catalog({"type":"COMPARE_WEAPONS","keyword":"C喷","other":"喷火器"})` 分别核对两把武器。版本以实际结果为准。查遗物来源用 `relics({"query":"小丑"})`，保留部件分组。

类别不明或需要确认同名候选时，再用 `RESOLVE_ENTITY`，参数为 `{"type":"RESOLVE_ENTITY","keyword":"刀哥","page":1}`。十种资料查询共用 `catalog` 的权限、冷却和结算，具体可见范围依当前委托而定。普通群消息的 `wiki` 仍提供候选按钮或直达链接，不下载页面。

1. `AgentServiceImpl.queryInput` 根据已登记的工具构造 `WarframeCatalogQuery`。`AgentCommandExecutor` 以原有群身份进入命令管线，`CatalogPlugin.handle` 将结构化参数交给 [WarframeCatalogServiceImpl](../nnm-warframe/src/main/java/com/nnm/bot/warframe/persistent/official/service/reference/impl/WarframeCatalogServiceImpl.java)。
2. `resolvePlayerName` 先通过 `resolvePublicName` 在共享名称索引中按社区别名、公开正式名称及译名匹配。赋能简称会反查公开全名，排除仅路径尾段相同的记录。`热学` 能查到 `赋能·热学`，`充沛` 等与 MOD 冲突时保留不同类别。用户已经指定赋能时直接用 `GET_ARCANE`。完整别名优先于推断的简称，`蜘蛛` 查 Oraxia，`GET_ARCANE` 查 `蜘蛛` 时仍为赋能。无精确物品时尝试公开武器名、别名及赋能简称纠错，最后查受管的 Wiki 词条。每页最多 6 项，返回公开类别、名称、来源和歧义标记。内部路径、原始 JSON、积分账户均不向模型公开。
3. 多候选不默认取首项。来源为“物品名称纠错”时应向玩家说明匹配的正式名称。没有任何候选时返回 `REJECTED` 和 `reason=ENTITY_NAME_NOT_MATCHED`，归还本轮预算。只有明确的名称未命中可引导模型继续查网页候选或询问玩家，权限或余额拒绝不能按未命中处理。
4. `GET_WARFRAME`、`GET_WEAPON`、`GET_MOD`、`GET_ARCANE`、`GET_BLUEPRINT`、`GET_DROP_SOURCES`、`GET_SOURCE_DROPS` 等继续使用已采纳资料。`wiki` 给出页面链接，网页攻略由 [Agent 可选检索](../../astrbot_plugin_nnm_agent/README.md) 补充。Java 不解析外部攻略，不增加资料表、向量索引或模型依赖。

[名称解析与快照说明](../docs/Warframe数据与命令实现.md#玩家名称在不同查询中的处理) 列出各入口的检索范围。物品查 `GET_DROP_SOURCES`，敌人或任务查 `GET_SOURCE_DROPS`。两者都接受别名，返回的实际奖励或来源名称才是核对依据。Wiki 同页名称仅用于检索本地官方目录，不能据此推定掉落。

### Wiki 页名与直读契约

`wiki` 使用结构化的 `keyword` 和可选的 `page`，调用方不再把页码拼入 `query`。关键词上限 100 字，页码默认 1，可取 1 至 20。普通群命令的数字后缀会先与完整页名核对，例如「wiki Update 43」保留版本号，其余数字按候选序号处理。下面展示 `tools/call` 的参数和成功时 `structuredContent.blocks[0].data` 的形状。

```json
{"name":"wiki","arguments":{"keyword":"刀哥","page":1}}
```

```json
{"records":[{"title":"Kullervo","href":"https://warframe.huijiwiki.com/wiki/Kullervo","exact":true,"ambiguous":false}],"current":1,"size":5,"total":1}
```

- [WarframeWikiSearchServiceImpl](../nnm-warframe/src/main/java/com/nnm/bot/warframe/persistent/curated/service/reference/impl/WarframeWikiSearchServiceImpl.java) 用当前 Wiki 检索名、正式页名和可落到这些页面的玩家别名匹配。两份来源快照有任一更换就重建派生索引。仅在精确集合为空时才为 `wiki` 计算模糊建议。`RESOLVE_ENTITY` 的 Wiki 分支只使用精确集合。
- [WikiPlugin](../nnm-warframe/src/main/java/com/nnm/bot/warframe/plugin/persistent/official/reference/WikiPlugin.java) 按分页前的总数标记歧义。只返回一项也可能是模糊建议或多项结果的末页。仅本轮成功、未截断、首页、总数与本页数量均为 1、`exact=true` 且 `ambiguous=false` 的回执可进入插件读页环节。
- `read_wiki` 是 [AstrBot 插件](../../astrbot_plugin_nnm_agent/wiki.py) 的本地工具。它复用当轮的 `wiki` 调用，传给 Java 的参数仅含页名关键词。用相同关键词同时请求第一页和正文只执行一次 Wiki 命令。权限、冷却、积分和幂等均走原命令管线。另行选择 `RESOLVE_ENTITY` 属于不同查询，按现有策略独立结算。
- 只有玩家明确指定 Wiki 时才提供正文直读。MCP 关闭后由插件核验站点和页名、读取或复用公开正文。Java 不接收任意网址或灰机密钥，不用网页修改游戏数据。读取失败仍可按已确认的资料回答，不能把页名当作正文证据，已完成的查询结算不变。
- 公开资料查询明确返回 `ENTITY_NAME_NOT_MATCHED` 时，模型可在原预算内按别称、地点和出场方式继续查证。该状态仅表示本地没有匹配记录，不能据此认定游戏中不存在。授权、积分和冷却拒绝不适用该逻辑。

## 入口和返回路径如何区分

`BotPlatform` 表示 OneBot 或 QQ 官方。`CommandExecutionSource` 表示谁要求 Java 执行这次命令。两者独立，QQ 官方发来的同一类群消息可以来自不同调用入口。

| 操作 | Java 入口与来源 | 回复由谁发送 |
| --- | --- | --- |
| 群里直接发 `wm 刀哥` | [CommandIngressServiceImpl](../nnm-core/src/main/java/com/nnm/bot/core/plugin/execution/impl/CommandIngressServiceImpl.java) 匹配命令，标记 `BOT_MESSAGE`，`dispatch` 按普通渠道分工执行 | Java 将 `CommandResult` 交给 `CommandResponseDispatcher`，渲染卡片、按钮并走渠道发送 |
| 群里问 `nnm 刀哥最低多少钱` | AstrBot 唤醒插件，选择 `market`。Java 通过 [BotMessageContext.forMcpCommand](../nnm-core/src/main/java/com/nnm/bot/core/messaging/model/BotMessageContext.java) 标记 `MCP`，只进入 `executeTool` | Java 将允许展示的字段经 HTTP 返回插件。AstrBot 汇总后回复原群 |
| 管理端 Art Bot 提问 | 页面先获取一次性票据，插件兑换身份后走相同的 `MCP` 入口 | 插件向发起请求的浏览器返回 `answer`，Java 不向群里发送这次回答 |

`dispatch` 和 `executeTool` 会拒绝与入口不符的上下文。两者共用 `executeAdmittedCommand`，分别拥有各自的结果处理逻辑。输入是文本还是 DTO 只决定是否调用 `Plugin.parse`，不决定回程。两个机器人各自收到相同群消息时，仍由各自入口的触发规则决定是否处理，MCP 无法阻止其他独立监听者回复。

### 如何读取 Plugin 的结果

[AgentCommandExecutor](src/main/java/com/nnm/bot/mcp/service/impl/AgentCommandExecutor.java) 在命令资源释放前将唯一的 `CommandResult` 交给 [AgentCommandResultMapper](src/main/java/com/nnm/bot/mcp/mapper/AgentCommandResultMapper.java)。转换器只识别公共回复块。它不依赖 Warframe 的图片模板，不执行渲染、群发送、权限判断或结算。

| 内容 | 工具结果 |
| --- | --- |
| 正文或 Markdown | `blocks[].text` 保存可读文字，后续公开 HTTPS 链接附在同一块的 `links`。命令按钮、回调和附件不进入工具结果。 |
| 结构化查询 | `blocks[].data` 来自业务 VO 的公开 JSON。世界状态读取 `items` 和可选的 `notice`，行情直接读取统计及采样点。 |
| 订阅列表 | 本人的规则在 `data.chatExamples`，包括 `label`、`example` 和 `notifyEnabled`。已关闭通知与没有规则是两种状态。 |
| 写操作确认 | 确认接口仅返回 `status` 和 `message`。优先取正文或结果标题，避免将整张个人列表带入确认回复。 |

例如查询 Tau 时，按 `items[].siteBounties[].jobs[]` 的据点、路线和档位读取普通及钢铁声望。对应奖励以 `staticRewardPools[].site` 为准，不按数组下标配对。`staticRewardPools[].rewards[]` 现在为对象，名称读取 `item`，有数据时还可读取 `count`、`probability` 或 `chance`。保留各来源的概率口径，缺失概率不能解释成零。其他地区的 `supplementalJobs[].candidateRewardPool` 只属于当前任务。候选池不代表实际结算。

熔城的 `data.steelPathBonus` 单独保存钢铁之路的保底规则。`guaranteedItem` 和 `guaranteedCount` 表示固定物品，`arcaneDrawCount` 是从 `arcaneCandidates` 中随机抽取的数量。无当轮赏金或资料不全时该字段缺省，不能把缺省解释成没有奖励。具体掉落尚未结算时不要宣称已获得某个赋能。

新增工具时在业务模块完善并测试命令 VO，确保关键事实可以直接从公开字段读取。模板分组、图片资源和协议过滤各有独立职责，参见[命令模板数据约定](../docs/命令模板数据约定.md)。

### 以订阅为例

1. `nnm 帮我订阅奸商` 对应 `subscribe`。目录和提案调用原 `CommandAccessPolicy` 做无副作用预检。受限命令不能靠直接提交工具名绕过检查。个人权限由原命令策略决定，MCP 不维护第二套用户角色或积分账户。
2. Java 解析订阅条件，展示费用和一次性确认码。此时尚未写入订阅，也未执行扣费。本人另发 `nnm 确认 确认码` 后，Java 先核对有效期和身份。其他人即使看到确认码也不能用掉它。校验通过后，只有第一个成功取走申请的请求能继续。随后复核费用，使用确认消息的最新群角色执行。变价或执行失败需重新申请。
3. 公共管线检查命令启用状态、权限、回执、冷却和积分。[SubscribePlugin](../nnm-warframe/src/main/java/com/nnm/bot/warframe/plugin/persistent/curated/watch/SubscribePlugin.java) 从上下文确定群和成员。订阅写入和积分操作在同一个事务内提交或回滚。只读查询在业务成功后用短事务结算。
4. 如果同一人另发新消息再次申请并确认相同订阅，[原订阅服务](../nnm-warframe/src/main/java/com/nnm/bot/warframe/persistent/curated/service/watch/impl/WarframeGroupWatchRuleServiceImpl.java) 会锁定成员，按群、成员、主题、条件键和值查找并复用已有规则。两次独立申请仍是两次命令，若将来配置收费，复用规则本身不会免除第二次命令费用。

同一群里未绑定 QQ 号的官方成员可以查无成员要求的免费裂缝。订阅、必须有积分账户的查询、连接后台仍按各自要求验证。维护操作直接使用管理业务服务，另验后台权限，不借用群主身份。

## 能力分组和人员权限

[application-system.yml](../nnm-app/src/main/resources/application-system.yml) 定义默认值，[AgentProperties](src/main/java/com/nnm/bot/mcp/config/AgentProperties.java) 负责绑定。密钥默认留空，MCP 关闭。用 Java 启动工作目录下已被 Git 忽略的 `config/application.yml` 设置 `nnm.agent.secret`，与 AstrBot 进程的 `NNM_AGENT_SECRET` 保持一致，至少 32 字符。以下为分组默认值，覆盖时只需改动目标键并重启 Java。

```yaml
nnm:
  agent:
    tools:
      world-state: true
      market: true
      wiki: true
      subscription: true
      maintenance: true
```

- `world-state` 管世界状态和轮换查询，`market` 管市场及行情，`wiki` 管页面链接、遗物、配装、翻译及紫卡分析，`catalog` 控制一个工具的十种查询。只想允许查询时，可将 `subscription` 和 `maintenance` 设为 `false`，这也会隐藏本人订阅列表。
- 分组关闭后会从目录移除，对直接提交工具名的请求仍执行校验。普通命令的机器人角色表和实例绑定保持原样。两个入口都受命令总开关和用户门槛约束。命令尚未落库或已停用时，不能靠开启分组来使用它。
- 群聊的基础条件是机器人与群绑定有效，原始发送者和消息可识别。成员账号可以为空。底层鉴权见 [DatabaseCommandAccessPolicy](../nnm-admin/src/main/java/com/nnm/bot/admin/service/bot/command/impl/DatabaseCommandAccessPolicy.java)。若命令另有 QQ 绑定或系统角色要求，也必须满足。智能体的「管理」人格不授予任何业务权限。

| 命令设置 | 可以通过 MCP 执行的人 |
| --- | --- |
| 群角色留空 | 满足其余门槛的成员，普通查询无需群主 |
| MEMBER | 已核实为群成员、管理员或群主的人 |
| ADMIN | 已核实的管理员和群主 |
| OWNER | 已核实的群主，管理员不满足 |
| 世界状态维护 | 绑定的后台账号另须有 `warframe:world:refresh`，群主不自动获得此权限 |

### 群角色从哪里来

沿用已经登记的机器人和群成员。Java 接收受信 AstrBot 插件提交的群事件信息，无需连接同一条 WebSocket 或等待两边收齐消息。普通命令仍按 Java 自己收到的事件判定角色。

| AstrBot 入口 | 机器人、群、发送者 | 本条角色来源 |
| --- | --- | --- |
| OneBot v11 | 机器人 QQ、群号、发送者 QQ | 原始群事件的 `sender.role` |
| QQ 官方 WebSocket 或 Webhook | 适配器 AppID、群 OpenID、成员 OpenID | [@ 消息](https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_at_message_create.html)和[全量群消息](https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/group_message_create.html)的 `author.member_role` |

1. 插件从当前发送者的原始群事件读取身份和角色，校对群、成员与消息 ID。机器人与群须在 NnmBot 中可解析。只有需要成员身份的操作才要求个人绑定。同名群和相似昵称不建立关联。
2. 持有共享密钥的服务通过 [AgentSessionDTO](src/main/java/com/nnm/bot/mcp/pojo/dto/AgentSessionDTO.java) 转交可选的 `groupRole`。只接受 `owner`、`admin`、`member`。未带角色时，仍可使用没有群角色要求且已获授权的工具。Java 信任受认证插件提交的角色，无法独立证明原事件内容，须保护两端凭据及 AstrBot 插件环境。
3. [AgentServiceImpl](src/main/java/com/nnm/bot/mcp/service/impl/AgentServiceImpl.java) 在建会话时固定本条角色。后续工具参数不得指定身份或角色。追问、确认各自使用新事件，不能从聊天历史、群名片、AstrBot 管理员身份或上一条群消息继承权限。
4. `nnm 状态` 显示当前入口和本条角色，`nnm 工具列表` 显示实际可用范围。两者不执行计费命令。QQ 官方入口若只接收 @ 事件，每次都发 `@机器人 nnm 问题`。

Art Bot 需要本人在群里发 `nnm 连接后台`。具有 `bot:command:view` 的登录用户通过 [AgentTicketController](src/main/java/com/nnm/bot/mcp/controller/AgentTicketController.java) 申请一次性票据，有效期 30 秒，群委托默认 15 分钟。网页继承对应成员身份，清除原消息携带的临时群角色。浏览器不能提交群身份或长期服务凭据。

## 协议边界

Java 模块沿用 Spring MVC、Jackson 和现有业务组件。当前是供受信 AstrBot 插件使用的 MCP 工具子集。普通调用分为授权、工具调用和关闭三个阶段，通信只接受本机回环且不带 Origin 的请求。

| POST | 凭据 | 行为 |
| --- | --- | --- |
| `/mcp/session` | 服务共享密钥 | 提交原生群事件身份或一次性票据，获取本轮令牌。连接后台、断开、本人确认等控制指令直接返回 |
| `/mcp/nnm` | 本轮令牌 | JSON-RPC 2.0，协议版本 2025-06-18，支持 initialize、notifications/initialized、ping、tools/list、tools/call。正文上限 16 KiB |
| `/mcp/close` | 本轮令牌 | 主动销毁令牌。未能关闭时由超时回收，原始事件去重记录仍保留 |

```json
{"jsonrpc":"2.0","id":"call-1","method":"tools/call","params":{"name":"steel-fissures","arguments":{}}}
```

现有客户端需要工具发现和调用，因此服务只声明 tools。[MCP 生命周期规范](https://modelcontextprotocol.io/specification/2025-06-18/basic/lifecycle) 允许双方按能力协商。这里的群身份委托和关闭接口由本项目定义，协议版本固定，未实现完整的通用传输、远程认证、资源或提示模板。仅把地址填进第三方客户端无法完成群授权。共享密钥代表对 AstrBot 进程的信任，持有者能声明平台身份和本条群角色，不能给模型、网页或不受信的客户端。若要接入通用客户端，建议采用 [官方 Java SDK](https://github.com/modelcontextprotocol/java-sdk) 管理传输及生命周期，另设计用户授权，复用现有工具白名单、命令执行和积分边界。

## 识图参数

群聊明确指定命令并附单图时，开启识图的插件只向视觉模型传入当轮 QQ 图片。Java 的 MCP 工具从 `query`、`image` 中二选一，后者是识图字段。示例为 `riven-analyse({"image":{"weapon":"伯斯顿","attributes":[{"name":"多重射击","value":"+99.7%"}],"rank":8}})` 和 `market-batch-price({"image":{"items":["商品甲","商品乙"],"rewardSelection":true}})`。同名格子不合并，多选一奖励不合计。

## 轮换维护与截图补录

`refresh-vendors` 检查言录使、娜塔喀萨和玄骸武器共用的发布快照。`refresh-descendia` 单独返回沉沦之地的楼层统计。两者均要求已绑定账号的刷新权限。

[初始化脚本](../sql/init.sql) 已包含娜塔喀萨补录命令、触发词与四套主题的用法卡片。仅首次创建时复制查询命令的机器人分工。原查询保持只读，不新增表。

| 普通命令文字示例 | 普通命令附一张图或引用一张图 | MCP 工具与唯一参数 |
| --- | --- | --- |
| `补录沉沦之地 普通 第2层 奖励为 内融核心` | `补录沉沦之地 普通 第2层`，截图含唯一候选全名 | `propose-descendia-reward` · `{"query":"普通 第2层 奖励为 内融核心"}` |
| `补录娜塔喀萨 YYYY-MM-DD 商品甲；商品乙` | 仅文字，日期用本周一 | `propose-natahgasa` · `{"query":"YYYY-MM-DD 商品甲；商品乙"}` |
| `补录言录使 商品甲、商品乙` | `补录言录使`，截图含当周可辨认的商品 | `propose-acrithis` · `{"query":"商品甲、商品乙"}` |
| `补录玄骸武器 武器全名 火焰 52.8%` | `补录玄骸武器`，截图有一把武器全名、中文元素和一个明确百分比 | `propose-weapon-bonus` · `{"query":"武器全名 火焰 52.8%"}` |

表中内容仅演示语法。四项补录的 `query` 或识图字段 `image.entry` 最多 1000 个字符，不含触发词。Java 不接受附件、图片链接、Base64 图片参数、业务选择键或工具参数中的确认指令。筛选时使用 [WarframeRotationScreenshot](../nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/ocr/WarframeRotationScreenshot.java) 和对应业务服务，不能根据纯图标猜元素。请先核实截图来自当期。

### 一次补录如何执行

1. 标准命令从普通入口匹配。群中直接以四个默认补录命令开头时，即使带 @，插件也给 Java 让路。要用 Agent，写 `nnm 补录言录使 商品甲、商品乙` 或 `@助手 nnm 帮我补录言录使 商品甲、商品乙`。用户直接给参数时按原文申请。主动要求更新大学习时，模型只能提取补缺候选，工具调用与确认由程序控制。
2. 普通入口检查机器人分工。MCP 检查 `nnm.agent.tools.maintenance`。两端都由 [DatabaseCommandAccessPolicy](../nnm-admin/src/main/java/com/nnm/bot/admin/service/bot/command/impl/DatabaseCommandAccessPolicy.java) 检查命令状态与本人权限。后台权限 `warframe:world:refresh` 在命令目录声明，普通管理员或群主身份不能代替。若错误配置积分扣除或奖励，两步都会拒绝。
3. [RotationEntryPlugin](../nnm-warframe/src/main/java/com/nnm/bot/warframe/plugin/runtime/worldstate/RotationEntryPlugin.java) 复用普通命令的准入和去重，在写事务外解析文字或读取原图，四个子类分别校验本周楼层、言录使商品、娜塔喀萨兑换项和本轮武器。图片仅在普通渠道读取，复用 Java 的 OCR 队列和上限。截图中的文字无法发起确认。
4. [WarframeRotationEntryServiceImpl](../nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/service/worldstate/impl/WarframeRotationEntryServiceImpl.java) 暂存候选、轮次、发起身份、命令和入口。`warframe.rotation-entry` 默认容纳 256 份预览，有效期 2 分钟。只留本机限时状态，不留原图或 OCR 全文。重启或换实例后需重新申请。
5. 核对预览后，原群本人发送 `补录言录使 确认 实际确认码`，使用申请时的触发词。Agent 申请用 `nnm 确认 实际确认码`，Art Bot 用 `确认 实际确认码`。MCP 控制入口只按确认码定位原命令，仍需执行普通命令。同一个人在普通与受托入口之间不能混用确认码。角色、身份和权限重新核对，其他人的尝试不会消耗申请。
6. 确认码只能原子取走一次，最终业务服务再核对轮次和候选。沿用 [Redis 条件写入](../nnm-warframe/src/main/java/com/nnm/bot/warframe/runtime/cache/WarframeRotationConfirmationCache.java)，只补缺失的人工结果。结果优先于 Wiki、所有群共享，随周次或商人轮次过期。已有人工结果需在原管理端更正。

### 为什么不关联两端收到的消息

[MessageInputServiceImpl](../nnm-core/src/main/java/com/nnm/bot/core/messaging/service/impl/MessageInputServiceImpl.java) 只允许持有接收账号连接的 Java 实例下载原图或解析明确引用。引用先看事件附件，再查同平台、同账号、同群的引用缓存，最后仅在渠道支持时读取原消息。找不到原图或有多张图片时，请直接附一张图。连接在处理期间转移时，旧节点停止执行。

MCP 命令通过 HTTP 返回结果，Java 的 MCP 服务必须可达。Java 无需保持该账号的群聊连接，也无需收到同一条群消息。[BotGroupCommandContextResolver](../nnm-core/src/main/java/com/nnm/bot/core/group/service/BotGroupCommandContextResolver.java) 仍要求发起账号已有启用的机器人记录、有效群绑定和逻辑群。不同渠道和 AppID 不共享消息标识或成员身份，不能按时间、昵称或文字猜测另一条消息。Java 只连了群内其他机器人时，把图直接发给获准处理该命令的普通机器人，或从已登记的 Agent 入口发送文字。未登记的账号须先配置绑定。

本地验证可运行 `sh mvnw -pl nnm-app -am -Dnnm.rotation.ocr=true test`，用中文字体和真实原生运行库识别临时生成的测试图。若有隔离的本机 Redis 测试实例，可追加 `-Dnnm.test.redis-port=测试端口` 验证并发补录与过期时间。

## 紫卡市场核验

群内手工录入可以发送 `紫卡热门词条上传 雷霆 正面 暴击伤害、多重射击、暴击几率、毒素伤害、弹匣容量 负面 冲击伤害、变焦、武器后坐力、弹药最大值、投射物速度`。这条示例会修改所有群共享的雷霆家族榜单。只发命令名可看说明。默认要求登记成员和群主，附加系统角色后同时校验，两端共用命令权限。

AstrBot 收到明确任务后，使用原始群事件和 `control=riven-review` 申请专用轮次。普通轮次与网页票据不可调用写工具。首次授权随响应提供武器家族目录，包含名称和紫卡类别。核验依赖 `riven-splice` 和 `riven-market-upload`。本轮目录获准的免费只读工具 `RESOLVE_ENTITY` 和 `translation` 可用于核对专名，执行时重新检查权限和费用。单批最长十分钟且不超过群消息去重窗口。批次交接通过 `riven-review <上一批令牌>` 和原始群事件进行，消费旧令牌，再核对群绑定、成员、系统角色、群消息角色与命令权限。平台群角色取自发起消息，不在后台主动查询。单次委托最多按目录家族数分批。每批调用次数独立，整次委托共用积分上限。先读融合返回的 `review`，包括市场族、原始 WM 榜、合法编码、采样轮次和上次操作编号。写入必须引用本轮读取的家族和轮次，附正面五项、负面零至五项、理由和至少两个不同站点的 HTTPS 来源。Java 验证理由长度及来源的协议、域名和数量，不抓取网页。理由、链接和任务进度由 AstrBot 插件在本地 SQLite 保存，供发起人查看或接续。

专用轮次的 `review.statistics` 与 WM 原榜同轮发布，复用两个直售窗口按挂牌 ID 去重后的数据。正、负词条分别统计挂牌量、已知独立卖家数、缺少卖家标识的挂牌数、要价中位数和达到选词价格门槛的挂牌数。`withCorePair` 统计同一张卡另有至少两个原榜前三正面词条的次数，排除词条自身。`combinations` 只列出至少出现两次的非核心正面组合和非核心正面与负核心的组合，`secondNegative` 指明第二个属性是否为负。计数使用相同的去重窗口，包含挂牌数、已知独立卖家数及达到价格门槛的挂牌数。统计不含卖家标识，也不作为成交记录，不参与原榜评分。旧轮次若无统计，自动核验保留原榜，等下一轮采集后再发起，无须补拉 WM。

市场统计字段 `market-statistics` 在 Redis 内省略为零的整数和为假的组合方向。读取时还原完整数字和布尔值，MCP 仍提供所有字段。原榜、趋势和统计继续在同一轮次原子发布。

每族核验有效期 30 天。独立的 `market-review:<市场族>` 值只保存成品榜 `board`、回执编号 `operation` 和核验时间 `reviewedAt`。写入时原子检查市场轮次和旧操作编号，防止覆盖并发维护。Agent 依据回执编号识别已提交但未收到响应的操作。正常采样、跨日计分和 WFSim 数据互相独立。核验只在展示时优先，过期后直接显示最新 WM 榜。

## 续聊、费用和幂等

- 群聊每条问题和追问都带 `nnm`。未唤醒时不记录旁人的群聊。新对话、清空记忆和重载插件会清除临时查询结果。
- 每次实时追问重新申请 Java 授权。Python 只在内存暂存最近一次全部成功的公开结果和回答顺序，行情最多 20 秒，其他查询最多 120 秒，任务更早截止时提前失效。权限变化后整批作废。有效期内筛选或复述不重复调用，改查钢铁模式或主动刷新是新查询。
- Java 的单轮令牌默认 60 秒。原始群事件默认按平台、机器人、群、发送者和消息 ID 去重 15 分钟。[AgentTurn.once](src/main/java/com/nnm/bot/mcp/service/impl/AgentTurn.java) 在同一轮内串行核对调用 ID 和校验后的参数，同一工具同参复用回执，复用编号改参数会被拒绝。默认最多 6 个调用编号、自动查询预算 20 分。预算只限制模型每轮可以自动发起的查询。原命令明确拒绝时恢复该次额度，结果未知时保留占用。业务余额、积分扣减与奖励均由原命令事务处理。模型超时不会撤销已提交的命令。
- 「帮我订阅第二个」可按本人的有效列表生成提案。确认必须另发 `nnm 确认 确认码`，由同一身份在 2 分钟内操作。确认时复核身份、权限和订阅费用，重复确认不会再次执行。新增、取消都沿用原有订阅插件。
- `tools/list` 中的 `subscribe`、`unsubscribe` 通过 `inputSchema.properties.condition.description` 提供所有开放主题的默认范围、组合规则和示例。权限与命令开关继续决定工具是否可见。普通命令和 MCP 共用参数解析、预览及落库校验。
- 仲裁可指定评级、任务、地点。例如 `{"condition":"仲裁 B级及以上 拦截"}`，同一场须为 B、A、S 级拦截，未评级不提醒。再加木星就只匹配木星。精确评级用 `B级`。裂缝按单一纪元匹配，古纪不包含安魂、全能。
- 赏金的 `condition` 使用普通命令语法。传 `扎里曼 歼灭 休眠的天使` 会预览“扎里曼 · 歼灭 且 休眠的天使”。每条订阅只申请一个目标，所有条件同时生效。不同目标分开申请并逐条确认。申请前和确认写入时均调用 Warframe 的订阅校验，赏金按地区目录核对，裂缝和仲裁按任务与地点核对。条件无效时不放宽到只匹配任务类型。取消旧项无需重验目标是否仍在目录中。
- Java 将原始请求标识、工具名和规范化参数编码成稳定的子事件编号，交给原命令管线认领。重建令牌、更换 RPC 编号和重新生成确认码不会改变同一群消息对应的业务编号。Art Bot 每次提问使用独立票据，避免两次「查裂缝」都被当成同一条「连接后台」消息的重放。
- 自动查询明确返回 `REJECTED` 或 `INTERACTION` 时恢复本轮积分额度，已使用的调用编号仍计入次数上限。写命令在事务开始后、预扣前复核价格。只读查询在运行前和结算前复核，若查询期间变价，查询可能已完成，但不会按新价扣费或返回成功结果。
- 授权、快照和回执有容量限制，进程重启、淘汰、切换实例后不能保证跨进程去重。多实例需保持同一次会话、授权与确认都在同一实例。两种渠道的消息 ID 不互通，同群双接时通过插件的 `group_adapter_id` 选定一个群聊入口。没有新增积分账户或 Agent 表。核验榜按市场族共享，任务游标和对话不写入 Redis。

### 哪些数据会保存

MCP 不追加工具调用、确认、预算或积分明细。会话、回执、待确认申请、网页票据及委托都在 Java 本机内存中，分别有容量和时限。一次性确认码被取走后立即失效。免费订阅也保留确认，便于发现主题、条件或取消对象理解有误。幂等只能避免同一操作重复生效。

数据库只按原有业务更新订阅规则和成员账户。发生积分变动时，账户更新余额、累计收支及 [最近 32 个操作摘要](../nnm-core/src/main/java/com/nnm/bot/core/group/domain/RecentOperationKeys.java)，超过上限就淘汰最旧的摘要。摘要不含原文、时间或金额，无法还原逐笔流水。免费且无奖励的查询不会更新积分摘要。事务测试用的 `test_ledger` 只在测试库中验证提交和回滚。

## 验证顺序

1. 按现有库情况核对未执行的 [手工 SQL](../sql/README.md)，包括 [06 页名和别名](../sql/06_wiki_pages_and_aliases.sql)。重启更新后的 Java 并安装 1.13.0 插件。用 `nnm 状态` 验证授权，再发 `nnm 你现在有哪些工具？` 查看实际目录。这两项不执行付费命令。
2. 同一人依次问「那现在有哪些普通裂缝？」「哪个最快」「那钢铁的呢」。第一次查普通裂缝，第二次可用仍有效的列表，第三次切换钢铁裂缝。其他成员不能接续该窗口。
3. 发 `wm 刀哥` 检查原机器人分工。斜杠命令交由宿主处理，NNM 插件不截断事件。若默认模型又改写交易卡，检查 AstrBot 的 `wake_prefix` 是否包含单独的 `/`。
4. 在后端根目录运行 `sh mvnw -pl nnm-app -am test`。在插件目录运行 `python -B -m unittest discover -v`，有 AstrBot 4.30.5 环境时再运行 `python -B tests/astrbot_smoke.py`。冒烟测试用本地替身模拟模型和 MCP，不能验证真实 QQ 投递、云端隧道或线上模型选择。


### 掉落来源与图鉴说明

`GET_DROP_SOURCES` 接受物品名称和页码。入口仍是 WikiPlugin，沿用原有授权、冷却、积分和幂等。每页最多 12 行，原有的 `source`、`sourceDropChancePercent`、`dropChancePercent` 和 `probabilityScope` 保持不变。新增 `sourceEnglish`、`sourceCategory` 及可缺省的 `sourceDescription`。两种概率都以百分数表示，只有已知后者为条件概率时才能相乘。

- `GET_SOURCE_DROPS` 按敌人或来源名查奖励，复用相同版本的掉落快照。中英文名称互相定位，保留同名的等级分表、轮次和分页，不能把分表相加。只对无额外概率范围、无分组且两项概率都存在的 `Mod Drops by Source` 补充 `perKillChancePercent`，以百分数计算为触发表概率乘表内概率再除以 100。其他表不推断单杀收益。
- MOD 与赋能等资料同时提供公开中英文名。名称索引容忍分隔符差异，候选仍按公开名称复核，内部资源路径不能当成名称命中。图鉴说明提供分布线索，不代表实测刷新频率。

[WarframeCatalogServiceImpl](../nnm-warframe/src/main/java/com/nnm/bot/warframe/persistent/official/service/reference/impl/WarframeCatalogServiceImpl.java) 先对 DROP_TABLE 快照分页，再将本页按来源列出的双语名称去重。[WarframeTranslationServiceImpl](../nnm-warframe/src/main/java/com/nnm/bot/warframe/persistent/official/service/reference/impl/WarframeTranslationServiceImpl.java) 在已采纳语言表中按官方名称索引批量找 Name 键，核对中英文原文及唯一性，再按同一路径的 Desc 键批量读取说明。两批查询都遵守启用和自维护覆盖规则。命中和未命中均由语言表版本管理，冷查最多两次字典查询，热查不读字典表。

说明只提供原文。重名、停用、缺键和任务结算奖池均不会借用敌人的地点说明。Java 不解析自然语言或计算刷新密度。Agent 可用说明比较掉落来源和提出刷取路线，只有在掌握对应实测数据时才能报告单位时间产出。

### 国际服周轮换补缺

授权成员可向 `propose-descendia-reward`、`propose-acrithis`、`propose-natahgasa` 传 `{"query":"本周候选"}`。只读返回 missing 和适用的 options，不分配确认码。固定项、已确认或已获有效报告的沉沦之地楼层不会进入缺口。使用下列纯文本申请预览，日期为游戏周起始周一（UTC）。

- `补录沉沦之地 YYYY-MM-DD 普通2=物品全名；钢铁6=物品全名`
- `补录娜塔喀萨 YYYY-MM-DD 商品*每份数量*份数=材料*数量+材料*数量；…` 仅支持文字，可只提交已知商品名，后补数量或完整报价。
- 言录使按当前剩余位置补录，不要求整组。每轮只允许一个预览，确认仍由同一群成员在原入口独立发送。人工与 GitHub 当轮按缺项合并，已有人工项不被覆盖，过期失效。模型和帖子不具备确认权。
