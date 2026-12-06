package com.nnm.bot.core.jmcomic.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Predicate;
import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

/** 只为命中过的请求主机复用 Cookie，避免跨镜像或重定向泄露登录态。 */
final class JmComicCookieJar implements CookieJar {
    private final Predicate<HttpUrl> allowedOrigin;
    private final ConcurrentMap<String, List<Cookie>> values = new ConcurrentHashMap<>();

    /**
     * 初始化JM Cookie JAR持有的状态与依赖。
     *
     * @param allowedOrigin 允许源站
     */
    JmComicCookieJar(Predicate<HttpUrl> allowedOrigin) {
        this.allowedOrigin = allowedOrigin;
    }

    /**
     * 保留{@code Hosts}。
     *
     * @param hosts {@code hosts}
     */
    void retainHosts(Set<String> hosts) {
        values.keySet().retainAll(hosts);
    }

    /**
     * 保存来源响应。
     *
     * @param url URL
     * @param cookies {@code cookies}
     */
    @Override
    public void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
        if (!allowedOrigin.test(url)) {
            return;
        }
        long now = System.currentTimeMillis();
        values.compute(url.host(), (host, existing) -> {
            List<Cookie> retained = new ArrayList<>(existing == null ? List.of() : existing);
            for (Cookie cookie : cookies) {
                retained.removeIf(old -> old.name().equals(cookie.name()) && old.domain().equals(cookie.domain())
                    && old.path().equals(cookie.path()));
                if (cookie.expiresAt() > now) {
                    retained.add(cookie);
                }
            }
            retained.removeIf(cookie -> cookie.expiresAt() <= now);
            return List.copyOf(retained);
        });
    }

    /**
     * 加载针对请求。
     *
     * @param url URL
     * @return 匹配到的Cookie列表
     */
    @Override
    public List<Cookie> loadForRequest(HttpUrl url) {
        if (!allowedOrigin.test(url)) {
            return List.of();
        }
        long now = System.currentTimeMillis();
        return values.getOrDefault(url.host(), List.of()).stream()
            .filter(cookie -> cookie.expiresAt() > now && cookie.matches(url)).toList();
    }
}
