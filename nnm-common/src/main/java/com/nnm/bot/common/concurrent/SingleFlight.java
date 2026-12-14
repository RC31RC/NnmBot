package com.nnm.bot.common.concurrent;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** 只共享同时在途的同键计算。调用者须提供不可变键和可共享结果，不能递归加载同一个键。 */
public final class SingleFlight<K, V> {
    private final ConcurrentHashMap<K, CompletableFuture<V>> pending = new ConcurrentHashMap<>();

    /** 首个调用在原线程执行。发布结果前移除占位，后续调用重新查询，异常不驻留。 */
    public V load(K key, Supplier<V> loader, Runnable onJoin) {
        CompletableFuture<V> owner = new CompletableFuture<>();
        CompletableFuture<V> existing = pending.putIfAbsent(key, owner);
        if (existing != null) {
            onJoin.run();
            try {
                return existing.join();
            } catch (CompletionException failure) {
                if (failure.getCause() instanceof RuntimeException cause)
                    throw cause;
                if (failure.getCause() instanceof Error cause)
                    throw cause;
                throw failure;
            }
        }
        try {
            V value = loader.get();
            pending.remove(key, owner);
            owner.complete(value);
            return value;
        } catch (RuntimeException | Error failure) {
            pending.remove(key, owner);
            owner.completeExceptionally(failure);
            throw failure;
        }
    }
}
