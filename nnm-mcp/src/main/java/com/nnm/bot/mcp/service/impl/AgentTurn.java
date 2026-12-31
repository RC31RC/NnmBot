package com.nnm.bot.mcp.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.mcp.service.impl.AgentCommandExecutor.Actor;
import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/** 一轮短期委托。每轮最多两项公开查询同时执行，不持有跨轮锁或数据库事务。 */
final class AgentTurn {
    final Actor actor;
    /** 群聊绑定平台原始消息，Art Bot 绑定本次提问的一次性票据。 */
    final String requestKey;
    final Instant deadline;
    final int limit;
    long remainingQueryBudget;
    boolean proposed;
    /** 仅可信群事件可申请专用轮次。限定本轮已读取的武器，不能从网页指定写入目标。 */
    boolean reviewing;
    int batchesLeft;
    private boolean retired;

    /** 仅在本批调用全部完成后交接一次。旧令牌不能并发发起新调用或重复领取积分预算。 */
    synchronized boolean retireReview() {
        if (!reviewing || retired || batchesLeft <= 0 || receipts.isEmpty() || !Instant.now().isBefore(deadline)
            || receipts.values().stream().anyMatch(receipt -> !receipt.result.isDone()))
            return false;
        retired = true;
        return true;
    }

    final Map<String, String> reviewRounds = new ConcurrentHashMap<>();

    /** 目录和直接调用共用授权范围，普通对话和网页不能进入核验写入口。 */
    boolean permitsTool(AgentTool tool) {
        return reviewing
            ? tool == AgentTool.RIVEN_SPLICE || tool == AgentTool.RIVEN_MARKET_UPLOAD || reviewReferenceLookup(tool)
            : tool != AgentTool.RIVEN_MARKET_UPLOAD;
    }

    /** 核验时只允许免费补查资料。普通问答仍按原命令的权限、冷却和标价执行。 */
    boolean reviewReferenceLookup(AgentTool tool) {
        return reviewing && (tool == AgentTool.CATALOG || tool == AgentTool.TRANSLATION);
    }

    private static final int READ_LIMIT = 2;
    /** 公平排队，独占操作不会被后续的查询一直插队。 */
    private final Semaphore permits = new Semaphore(READ_LIMIT, true);
    private final Map<String, Receipt> receipts = new LinkedHashMap<>();
    /** 网页查证可能跨越配置刷新。曾向本轮声明免费的查询不能在补查时变成收费操作。 */
    private final EnumSet<AgentTool> advertisedFree = EnumSet.noneOf(AgentTool.class);

    /** 同一调用身份只能对应同一份输入。 */
    private record Receipt(String name, Object arguments, CompletableFuture<ObjectNode> result) {
    }

    /** 建立当前用户独占的预算与回执空间。 */
    AgentTurn(Actor actor, String requestKey, Instant deadline, int limit, long remainingQueryBudget) {
        this.actor = actor;
        this.requestKey = requestKey;
        this.deadline = deadline;
        this.limit = limit;
        this.remainingQueryBudget = remainingQueryBudget;
    }

    /** 重读目录也不能撤回本轮已给出的零积分承诺。 */
    synchronized void advertiseFreeQuery(AgentTool tool) {
        advertisedFree.add(tool);
    }

    /** 同时到达的查询先在同一个临界区检查并预留额度，真正扣费仍由命令事务负责。 */
    synchronized boolean reserveBudget(AgentTool tool, long points) {
        if (points < 0 || points > remainingQueryBudget || (points > 0 && advertisedFree.contains(tool)))
            return false;
        remainingQueryBudget -= points;
        return true;
    }

    /** 只有首次执行且命令明确拒绝时才能归还本轮额度。 */
    synchronized void releaseBudget(long points) {
        remainingQueryBudget += points;
    }

    /** 先登记在途回执，再在锁外执行。重试或同参新编号等待同一份结果，不占用额外执行许可。 */
    ObjectNode once(String id, String name, Object arguments, boolean publicQuery, Supplier<ObjectNode> operation) {
        Receipt receipt;
        boolean owner;
        synchronized (this) {
            if (retired || !Instant.now().isBefore(deadline))
                throw new IllegalArgumentException("轮次过期");
            Receipt known = receipts.get(id);
            if (known != null && (!known.name.equals(name) || !Objects.equals(known.arguments, arguments)))
                throw new IllegalArgumentException("调用编号冲突");
            if (known == null && receipts.size() >= limit)
                throw new IllegalArgumentException("已达轮次上限");
            if (known == null)
                known = receipts.values().stream()
                    .filter(previous -> previous.name.equals(name) && Objects.equals(previous.arguments, arguments))
                    .findFirst().orElse(null);
            owner = known == null;
            receipt = owner ? new Receipt(name, arguments instanceof JsonNode node ? node.deepCopy() : arguments,
                new CompletableFuture<>()) : known;
            receipts.put(id, receipt);
        }
        if (!owner)
            return receipt.result.join();

        // 个人操作和维护占满两个许可，连同 proposed 的检查与写入一起串行化。
        int required = publicQuery ? 1 : READ_LIMIT;
        permits.acquireUninterruptibly(required);
        try {
            if (!Instant.now().isBefore(deadline))
                throw new IllegalArgumentException("轮次过期");
            ObjectNode output = operation.get();
            receipt.result.complete(output);
            return output;
        } catch (RuntimeException | Error failure) {
            // 即使执行结果未知也不能删除回执，否则等待者重试可能再次扣费。
            receipt.result.completeExceptionally(failure);
            throw failure;
        } finally {
            permits.release(required);
        }
    }
}
