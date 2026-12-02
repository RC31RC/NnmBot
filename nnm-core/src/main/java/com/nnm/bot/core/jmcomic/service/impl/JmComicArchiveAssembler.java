package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.constant.JmComicFormat;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadTarget;
import com.nnm.bot.core.jmcomic.service.JmComicPdfService;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Component;

/** 按作品章节顺序合成已下载文件，并校验各章页数、解压资源和最终文件大小。 */
@Component
class JmComicArchiveAssembler {
    private static final int BUFFER_BYTES = 64 * 1024;
    private static final Set<String> IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp");

    /** 整部作品共享的文件预算。 */
    @Resource
    private JmComicProperties properties;
    /** 将 ZIP 图片逐页写入 PDF。 */
    @Resource
    private JmComicPdfService pdfService;

    JmComicDocument assemble(JmComicDownloadTarget downloadTarget, String title, List<String> chapterIds,
        List<Path> files, Path workspace) {
        JmComicFormat format = downloadTarget.format();
        Path target = workspace.resolve(fileName(title, downloadTarget.artifactId(), format));
        Limits limits = new Limits(properties.getMaxChapterPages(), properties.getMaxDownloadBytes());
        try {
            if (format == JmComicFormat.PDF) {
                assembleChapterPdf(files.getFirst(), workspace, target, limits);
            } else {
                assembleZip(chapterIds, files, target, limits);
            }
            long maxBytes =
                format == JmComicFormat.PDF ? properties.getMaxPdfBytes() : properties.getMaxDownloadBytes();
            long size = Files.size(target);
            if (size > maxBytes) {
                JmComicErrorCode error = format == JmComicFormat.PDF ? JmComicErrorCode.PDF_OUTPUT_TOO_LARGE
                    : JmComicErrorCode.DOWNLOAD_TOO_LARGE;
                throw new BusinessException(error, error.getMessage().formatted(size, maxBytes));
            }
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
        } catch (IOException failure) {
            throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID, failure);
        }
        return new JmComicDocument(downloadTarget.albumId(), title, limits.pages, format, target, workspace);
    }

    private void assembleChapterPdf(Path file, Path workspace, Path target, Limits limits) throws IOException {
        if (isPdf(file)) {
            assembleExistingPdf(file, workspace, target, limits);
            return;
        }
        try (PDDocument document = new PDDocument(pdfScratch(workspace))) {
            appendZipImages(document, file, workspace, limits);
            document.save(target.toFile());
        }
    }

    private void assembleExistingPdf(Path file, Path workspace, Path target, Limits limits) throws IOException {
        try (PDDocument chapter = openPdf(file, workspace)) {
            limits.addChapterPages(chapter.getNumberOfPages());
            if (chapter.getNumberOfPages() > 1) {
                try (PDDocument output = new PDDocument(pdfScratch(workspace))) {
                    pdfService.appendChapter(output, chapter);
                    output.save(target.toFile());
                    return;
                }
            }
        }
        Files.move(file, target);
    }

    private void appendZipImages(PDDocument document, Path file, Path workspace, Limits limits) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<? extends ZipEntry> images = images(zip, limits);
            Path directory = Files.createTempDirectory(workspace, "pages-");
            List<Path> paths = new ArrayList<>(images.size());
            for (ZipEntry entry : images) {
                Path image = directory.resolve(paths.size() + extension(entry.getName()));
                try (OutputStream out = Files.newOutputStream(image)) {
                    copyZipEntry(zip, entry, out, limits);
                }
                paths.add(image);
            }
            pdfService.appendPages(document, paths);
            for (Path image : paths) {
                Files.delete(image);
            }
            Files.delete(directory);
        }
    }

    private void assembleZip(List<String> chapterIds, List<Path> files, Path target, Limits limits) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            out.setLevel(Deflater.NO_COMPRESSION);
            for (int index = 0; index < files.size(); index++) {
                Path file = files.get(index);
                String folder = String.format(Locale.ROOT, "%03d-jm-%s/", index + 1, chapterIds.get(index));
                if (isPdf(file)) {
                    try (PDDocument chapter = openPdf(file, target.getParent())) {
                        limits.addChapterPages(chapter.getNumberOfPages());
                    }
                    limits.consumeBytes(Files.size(file));
                    out.putNextEntry(new ZipEntry(folder + "chapter.pdf"));
                    Files.copy(file, out);
                    out.closeEntry();
                } else {
                    writeZipImages(file, out, folder, limits);
                }
            }
        }
    }

    private void writeZipImages(Path file, ZipOutputStream out, String folder, Limits limits) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<? extends ZipEntry> images = images(zip, limits);
            for (int index = 0; index < images.size(); index++) {
                ZipEntry entry = images.get(index);
                // 只输出自有章节和页码命名，归档中的路径不会传递给文件系统或下游。
                String name = String.format(Locale.ROOT, "%04d%s", index + 1, extension(entry.getName()));
                // 上游图片已压缩，直接写入 ZIP 并在同一遍流式复制中核对长度和 CRC。
                ZipEntry output = new ZipEntry(folder + name);
                output.setMethod(ZipEntry.STORED);
                output.setSize(entry.getSize());
                output.setCrc(entry.getCrc());
                out.putNextEntry(output);
                copyZipEntry(zip, entry, out, limits);
                out.closeEntry();
            }
        }
    }

    private List<? extends ZipEntry> images(ZipFile zip, Limits limits) {
        checkEntryCount(zip);
        List<? extends ZipEntry> images = zip.stream().filter(JmComicArchiveAssembler::isImage)
            .sorted((left, right) -> JmPageOrder.compare(left.getName(), right.getName())).toList();
        limits.addChapterPages(images.size());
        return images;
    }

    private void checkEntryCount(ZipFile zip) {
        if (zip.size() > 2L * properties.getMaxChapterPages() + 32) {
            throw new BusinessException(JmComicErrorCode.ARCHIVE_ENTRY_LIMIT);
        }
    }

    private static boolean isImage(ZipEntry entry) {
        return !entry.isDirectory() && extension(entry.getName()) != null;
    }

    private void copyZipEntry(ZipFile zip, ZipEntry entry, OutputStream out, Limits limits) throws IOException {
        limits.checkBytes(entry.getSize());
        try (CheckedInputStream input = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
            byte[] buffer = new byte[BUFFER_BYTES];
            long size = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                limits.consumeBytes(count);
                out.write(buffer, 0, count);
                size += count;
            }
            if (size == 0 || size != entry.getSize() || input.getChecksum().getValue() != entry.getCrc()) {
                throw new IOException("JM ZIP entry does not match its size or checksum");
            }
        }
    }

    private static boolean isPdf(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return "%PDF-".equals(new String(input.readNBytes(5), StandardCharsets.US_ASCII));
        }
    }

    private static PDDocument openPdf(Path path, Path workspace) throws IOException {
        return PDDocument.load(path.toFile(), pdfScratch(workspace));
    }

    private static MemoryUsageSetting pdfScratch(Path workspace) {
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(workspace.toFile());
    }

    private static String extension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return IMAGE_EXTENSIONS.stream().filter(lower::endsWith).findFirst().orElse(null);
    }

    private static String fileName(String title, String artifactId, JmComicFormat format) {
        String safe = StrUtil.trim(title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_"));
        int length = safe.offsetByCodePoints(0, Math.min(60, safe.codePointCount(0, safe.length())));
        return StrUtil.blankToDefault(safe.substring(0, length), "jm") + '-' + artifactId + '.' + format.extension();
    }

    /** 分章校验页数，整部共用解压字节预算。 */
    private static final class Limits {
        private final int maxChapterPages;
        private final long maxBytes;
        private int pages;
        private long bytes;

        private Limits(int maxChapterPages, long maxBytes) {
            this.maxChapterPages = maxChapterPages;
            this.maxBytes = maxBytes;
        }

        private void addChapterPages(int count) {
            if (count == 0) {
                throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID);
            }
            if (count > maxChapterPages) {
                throw new BusinessException(JmComicErrorCode.CHAPTER_PAGE_LIMIT);
            }
            pages = Math.addExact(pages, count);
        }

        private void checkBytes(long count) {
            if (count > maxBytes - bytes) {
                JmComicErrorCode error = JmComicErrorCode.ARCHIVE_UNPACK_SIZE_LIMIT;
                throw new BusinessException(error, error.getMessage().formatted(maxBytes));
            }
        }

        private void consumeBytes(long count) {
            checkBytes(count);
            bytes += count;
        }
    }
}
