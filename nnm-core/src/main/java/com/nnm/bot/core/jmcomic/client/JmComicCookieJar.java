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

    JmComicCookieJar(Predicate<HttpUrl> allowedOrigin) {
        this.allowedOrigin = allowedOrigin;
    }

    void retainHosts(Set<String> hosts) {
        values.keySet().retainAll(hosts);
    }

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
