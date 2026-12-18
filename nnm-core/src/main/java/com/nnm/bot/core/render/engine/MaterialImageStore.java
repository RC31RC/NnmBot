package com.nnm.bot.core.render.engine;

import com.nnm.bot.core.render.engine.MaterialImageCache.CachedImage;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;

/** 单实例共享的本地公共素材目录。文件名仅含 URL 摘要和到期时刻，重启时只索引元数据。 */
@Slf4j
final class MaterialImageStore {
    private static final Pattern FILE = Pattern.compile("([a-f0-9]{64})-([0-9]{1,18})[.]asset");
    private static final int MAX_METADATA = 1024;
    private static final int MIN_WEIGHT = 4096;
    private final Path directory;
    private final long budget;
    private final long ttlMillis;
    private final Clock clock;
    private final Map<String, Entry> entries = new LinkedHashMap<>(32, .75F, true);
    private long weight;
    private boolean initialized;
    private boolean disabled;

    /** 目录故障只停用本次进程的磁盘层，内存和远程加载仍可用。 */
    MaterialImageStore(Path directory, long budget, long ttlMillis, Clock clock) {
        this.directory = directory;
        this.budget = budget;
        this.ttlMillis = ttlMillis;
        this.clock = clock;
    }

    /** 首次使用时淘汰过期和超预算文件，不触碰其他业务文件。 */
    private void initialize() throws IOException {
        if (initialized)
            return;
        Files.createDirectories(directory);
        try (Stream<Path> files = Files.list(directory)) {
            List<Entry> saved = files.filter(path -> FILE.matcher(path.getFileName().toString()).matches())
                .map(this::metadata).filter(Objects::nonNull).sorted(Comparator.comparingLong(Entry::created)).toList();
            for (Entry entry : saved) {
                if (entry.expires() <= clock.millis() || entry.weight() > budget) {
                    Files.deleteIfExists(entry.path());
                    continue;
                }
                reserve(entry);
            }
        }
        initialized = true;
    }

    /** 重新配置更短的保留期时，旧文件同样受限。 */
    private Entry metadata(Path path) {
        try {
            Matcher name = FILE.matcher(path.getFileName().toString());
            BasicFileAttributes attributes =
                Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!name.matches() || !attributes.isRegularFile())
                return null;
            long created = attributes.lastModifiedTime().toMillis();
            long expires = Math.min(Long.parseLong(name.group(2)), created + ttlMillis);
            return new Entry(name.group(1), path, created, expires, Math.max(MIN_WEIGHT, attributes.size()));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** 写入前按最近访问顺序回收空间，最小计费单位同时限制小文件数量。 */
    private void reserve(Entry entry) throws IOException {
        remove(entry.key());
        while (weight + entry.weight() > budget)
            remove(entries.keySet().iterator().next());
        entries.put(entry.key(), entry);
        weight += entry.weight();
    }

    /** 删除本目录管理的单个文件及索引。 */
    private void remove(String key) throws IOException {
        Entry previous = entries.remove(key);
        if (previous != null) {
            weight -= previous.weight();
            Files.deleteIfExists(previous.path());
        }
    }

    /** 校验长度和摘要后再交回浏览器，读盘不会延长有效期。 */
    synchronized CachedImage read(String url) {
        if (disabled || budget == 0)
            return null;
        String key = key(url);
        try {
            initialize();
            Entry entry = entries.get(key);
            if (entry == null)
                return null;
            if (entry.expires() > clock.millis()
                && entry.weight() <= MaterialImageCache.MAX_ENTRY_BYTES + MAX_METADATA) {
                try (DataInputStream input =
                    new DataInputStream(Files.newInputStream(entry.path(), LinkOption.NOFOLLOW_LINKS))) {
                    String type = input.readUTF();
                    boolean cors = input.readBoolean();
                    byte[] checksum = input.readNBytes(32);
                    byte[] body = input.readNBytes(MaterialImageCache.MAX_ENTRY_BYTES + 1);
                    if (body.length > 0 && body.length <= MaterialImageCache.MAX_ENTRY_BYTES
                        && type.startsWith("image/") && MessageDigest.isEqual(checksum, sha256(body)))
                        return new CachedImage(body, type, entry.expires(), cors);
                } catch (IOException failure) {
                    log.debug("无法读取本地素材，将重新下载", failure);
                }
            }
            remove(key);
        } catch (IOException | UncheckedIOException | SecurityException failure) {
            disable(failure);
        }
        return null;
    }

    /** 正文、响应类型及校验值在同一文件中原子发布，防止重启后读到半份素材。 */
    synchronized void write(String url, CachedImage image) {
        if (disabled || budget == 0 || image.expires() <= clock.millis() || image.contentType().length() > 256)
            return;
        try {
            initialize();
            String key = key(url);
            Path target = directory.resolve(key + "-" + image.expires() + ".asset");
            Path temporary = Files.createTempFile(directory, ".asset-", ".tmp");
            try {
                try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE);
                    DataOutputStream output =
                        new DataOutputStream(new BufferedOutputStream(Channels.newOutputStream(channel)))) {
                    output.writeUTF(image.contentType());
                    output.writeBoolean(image.publicCors());
                    output.write(sha256(image.body()));
                    output.write(image.body());
                    output.flush();
                    channel.force(true);
                }
                long bytes = Math.max(MIN_WEIGHT, Files.size(temporary));
                if (bytes > budget)
                    return;
                reserve(new Entry(key, target, clock.millis(), image.expires(), bytes));
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | UncheckedIOException | SecurityException failure) {
            disable(failure);
        }
    }

    /** 磁盘故障不阻断图片回复，也避免每个图标重复报错。 */
    private void disable(Exception failure) {
        disabled = true;
        entries.clear();
        log.warn("本地图片素材缓存不可用，本次运行仅使用内存缓存", failure);
    }

    /** 完整地址包含版本参数，磁盘不保存明文地址。 */
    private static String key(String url) {
        return HexFormat.of().formatHex(sha256(url.getBytes(StandardCharsets.UTF_8)));
    }

    /** URL 和图片正文均使用 SHA-256。 */
    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 unavailable", failure);
        }
    }

    /** 文件的有效期、路径和预算占用。 */
    private record Entry(String key, Path path, long created, long expires, long weight) {
    }
}
