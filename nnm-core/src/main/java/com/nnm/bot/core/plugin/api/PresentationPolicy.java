package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.InteractionPolicy;

import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.channel.constant.BotPlatform;
import java.util.List;
import java.util.Objects;

/** Markdown 交互偏好及平台/会话覆盖；不限制命令返回的内容类型。 */
public record PresentationPolicy(InteractionPolicy interaction, List<Override> overrides) {
    /**
     * 初始化呈现策略持有的状态与依赖。
     *
     * @param interaction 交互
     * @param overrides {@code overrides}
     */
    public PresentationPolicy {
        Objects.requireNonNull(interaction, "interaction");
        overrides = overrides == null ? List.of() : List.copyOf(overrides);
        if (overrides.stream().map(item -> item.platform() + ":" + item.scope()).distinct().count() != overrides.size())
            throw new IllegalArgumentException("Duplicate presentation override");
    }

    public record Override(BotPlatform platform, BotMessageScope scope, InteractionPolicy interaction) {
        /**
         * 初始化覆盖持有的状态与依赖。
         *
         * @param platform 平台
         * @param scope 作用域
         * @param interaction 交互
         */
        public Override {
            Objects.requireNonNull(platform, "platform");
            Objects.requireNonNull(interaction, "interaction");
        }
    }

    /**
     * 解析呈现策略。
     *
     * @param platform 平台
     * @param scope 作用域
     * @return 呈现策略
     */
    public PresentationPolicy resolve(BotPlatform platform, BotMessageScope scope) {
        Override selected = overrides.stream().filter(item -> item.platform() == platform && item.scope() == scope)
            .findFirst().orElseGet(() -> overrides.stream()
                .filter(item -> item.platform() == platform && item.scope() == null).findFirst().orElse(null));
        return selected == null ? this : new PresentationPolicy(selected.interaction(), List.of());
    }

    /**
     * 创建采用默认值的呈现策略。
     *
     * @return 呈现策略
     */
    public static PresentationPolicy defaults() {
        return new PresentationPolicy(InteractionPolicy.PREFER_NATIVE, List.of());
    }
}
