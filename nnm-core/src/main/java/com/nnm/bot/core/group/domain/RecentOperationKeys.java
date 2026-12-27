package com.nnm.bot.core.group.domain;

import com.nnm.bot.common.digest.Sha256;
import java.util.LinkedHashSet;
import java.util.Set;

/** 随账户锁一起更新的有限去重窗口。只保留最近 32 个摘要，不保存消息内容、金额或对战结果。 */
public final class RecentOperationKeys {
    private static final int LIMIT = 32;
    private static final int WIDTH = 32;

    /** 无实例状态。 */
    private RecentOperationKeys() {}

    /** 命令预检查允许未配置的空扣费键。 */
    public static boolean contains(String keys, String key) {
        return key != null && !key.isBlank() && keys != null && !keys.isEmpty()
            && ("," + keys + ",").contains("," + digest(key) + ",");
    }

    /** 只在事务内实际生效后登记。 */
    public static String add(String keys, String key) {
        return merge(digest(key), keys);
    }

    /** 两个账户的摘要各自按新到旧排列，交替合并以免一方挤掉另一方全部近期请求。 */
    public static String merge(String first, String second) {
        String[] left = first == null || first.isEmpty() ? new String[0] : first.split(",");
        String[] right = second == null || second.isEmpty() ? new String[0] : second.split(",");
        Set<String> merged = new LinkedHashSet<>();
        for (int i = 0; i < Math.max(left.length, right.length) && merged.size() < LIMIT; i++) {
            if (i < left.length)
                merged.add(left[i]);
            if (i < right.length && merged.size() < LIMIT)
                merged.add(right[i]);
        }
        return String.join(",", merged);
    }

    /** 与迁移脚本的 UTF-8 摘要格式一致。 */
    private static String digest(String key) {
        return Sha256.hex(key).substring(0, WIDTH);
    }
}
