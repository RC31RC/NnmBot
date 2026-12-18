package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.constant.JmComicFormat;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadTarget;
import com.nnm.bot.core.jmcomic.model.JmComicPageFileDTO;
import com.nnm.bot.core.jmcomic.service.JmComicPdfService;
import jakarta.annotation.Resource;
import java.awt.image.BufferedImage;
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
import javax.imageio.ImageIO;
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
    private JmComicProperties jmComicProperties;
    /** 将 ZIP 图片逐页写入 PDF。 */
    @Resource
    private JmComicPdfService jmComicPdfService;

    /**
     * 返回{@code assemble}。
     *
     * @param downloadTarget 下载目标
     * @param title 标题
     * @param chapterIds 章节标识集合
     * @param files 文件
     * @param workspace 工作区
     * @return JM文档
     */
    JmComicDocument assemble(JmComicDownloadTarget downloadTarget, String title, List<String> chapterIds,
        List<Path> files, Path workspace) {
        JmComicFormat format = downloadTarget.format();
        Path target = workspace.resolve(fileName(title, downloadTarget.artifactId(), format));
        Limits limits = new Limits(jmComicProperties.getMaxChapterPages(), jmComicProperties.getMaxDownloadBytes());
        try {
            if (format == JmComicFormat.PDF) {
                assembleChapterPdf(files.getFirst(), workspace, target, limits);
            } else {
                assembleZip(chapterIds, files, target, limits);
            }
            validateOutput(target, format);
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
        } catch (IOException failure) {
            throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID, failure);
        }
        return new JmComicDocument(downloadTarget.albumId(), title, limits.pages, format, target, workspace);
    }

    /** 单章 PDF 和单章 ZIP 都要求阅读页齐全，成品仍按原命令类型校验和缓存。 */
    JmComicDocument assembleReaderPages(JmComicDownloadTarget downloadTarget, String title, String chapter,
        List<JmComicPageFileDTO> pages, Path workspace) {
        JmComicFormat format = downloadTarget.format();
        Path target = workspace.resolve(fileName(title, downloadTarget.artifactId(), format));
        Limits limits = new Limits(jmComicProperties.getMaxChapterPages(), jmComicProperties.getMaxDownloadBytes());
        limits.addChapterPages(pages.size());
        try {
            if (format == JmComicFormat.ZIP) {
                writeReaderZip(target, chapter, pages, limits);
            } else {
                try (PDDocument document = new PDDocument(pdfScratch(workspace))) {
                    jmComicPdfService.appendPages(document, pages);
                    document.save(target.toFile());
                }
            }
            validateOutput(target, format);
            for (JmComicPageFileDTO page : pages) {
                Files.delete(page.path());
            }
        } catch (IOException failure) {
            throw new BusinessException(JmComicErrorCode.IMAGE_READ_FAILED, failure);
        }
        return new JmComicDocument(downloadTarget.albumId(), title, limits.pages, format, target, workspace);
    }

    /** 按整部归档的章节目录逐页写入原尺寸 PNG，避免二次有损压缩。 */
    private void writeReaderZip(Path target, String chapter, List<JmComicPageFileDTO> pages, Limits limits)
        throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            out.setLevel(Deflater.NO_COMPRESSION);
            for (int index = 0; index < pages.size(); index++) {
                BufferedImage image = JmComicPageImages.read(pages.get(index), jmComicProperties.getMaxImagePixels(),
                    Integer.MAX_VALUE);
                try {
                    ZipEntry entry = new ZipEntry(String.format(Locale.ROOT, "001-jm-%s/%04d.png", chapter, index + 1));
                    out.putNextEntry(entry);
                    if (!ImageIO.write(image, "png", out)) {
                        throw new BusinessException(JmComicErrorCode.IMAGE_FORMAT_INVALID);
                    }
                    out.closeEntry();
                    limits.consumeBytes(entry.getSize());
                } finally {
                    image.flush();
                }
            }
        }
    }

    /** 发布或缓存前统一检查成品大小。 */
    private void validateOutput(Path target, JmComicFormat format) throws IOException {
        long maxBytes = format == JmComicFormat.PDF ? jmComicProperties.getMaxPdfBytes()
            : jmComicProperties.getMaxDownloadBytes();
        long size = Files.size(target);
        if (size > maxBytes) {
            JmComicErrorCode error = format == JmComicFormat.PDF ? JmComicErrorCode.PDF_OUTPUT_TOO_LARGE
                : JmComicErrorCode.DOWNLOAD_TOO_LARGE;
            throw new BusinessException(error, error.getMessage().formatted(size, maxBytes));
        }
    }

    /**
     * 处理{@code assemble}章节PDF相关状态。
     *
     * @param file 文件
     * @param workspace 工作区
     * @param target 目标
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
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

    /**
     * 处理{@code assemble}已有PDF相关状态。
     *
     * @param file 文件
     * @param workspace 工作区
     * @param target 目标
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
    private void assembleExistingPdf(Path file, Path workspace, Path target, Limits limits) throws IOException {
        try (PDDocument chapter = openPdf(file, workspace)) {
            limits.addChapterPages(chapter.getNumberOfPages());
            if (chapter.getNumberOfPages() > 1) {
                try (PDDocument pdDocument = new PDDocument(pdfScratch(workspace))) {
                    jmComicPdfService.appendChapter(pdDocument, chapter);
                    pdDocument.save(target.toFile());
                    return;
                }
            }
        }
        Files.move(file, target);
    }

    /**
     * 追加ZIP图片集合。
     *
     * @param document 文档
     * @param file 文件
     * @param workspace 工作区
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
    private void appendZipImages(PDDocument document, Path file, Path workspace, Limits limits) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<? extends ZipEntry> images = images(zip, limits);
            Path directory = Files.createTempDirectory(workspace, "pages-");
            List<JmComicPageFileDTO> paths = new ArrayList<>(images.size());
            for (ZipEntry entry : images) {
                Path image = directory.resolve(paths.size() + extension(entry.getName()));
                try (OutputStream out = Files.newOutputStream(image)) {
                    copyZipEntry(zip, entry, out, limits);
                }
                paths.add(new JmComicPageFileDTO(image, 0));
            }
            jmComicPdfService.appendPages(document, paths);
            for (JmComicPageFileDTO image : paths) {
                Files.delete(image.path());
            }
            Files.delete(directory);
        }
    }

    /**
     * 处理{@code assemble}ZIP相关状态。
     *
     * @param chapterIds 章节标识集合
     * @param files 文件
     * @param target 目标
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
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

    /**
     * 写入ZIP图片集合。
     *
     * @param file 文件
     * @param out {@code out}
     * @param folder {@code folder}
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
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

    /**
     * 返回符合当前条件的图片集合。
     *
     * @param zip ZIP
     * @param limits 上限
     * @return 匹配到的{@code extends}ZIP记录列表
     */
    private List<? extends ZipEntry> images(ZipFile zip, Limits limits) {
        checkEntryCount(zip);
        List<? extends ZipEntry> images = zip.stream().filter(JmComicArchiveAssembler::isImage)
            .sorted((left, right) -> JmPageOrder.compare(left.getName(), right.getName())).toList();
        limits.addChapterPages(images.size());
        return images;
    }

    /**
     * 校验记录数量。
     *
     * @param zip ZIP
     */
    private void checkEntryCount(ZipFile zip) {
        if (zip.size() > 2L * jmComicProperties.getMaxChapterPages() + 32) {
            throw new BusinessException(JmComicErrorCode.ARCHIVE_ENTRY_LIMIT);
        }
    }

    /**
     * 判断图像是否成立。
     *
     * @param entry 记录
     * @return 图像是否成立
     */
    private static boolean isImage(ZipEntry entry) {
        return !entry.isDirectory() && extension(entry.getName()) != null;
    }

    /**
     * 复制ZIP记录。
     *
     * @param zip ZIP
     * @param entry 记录
     * @param out 接收本次输出的目标流
     * @param limits 上限
     * @throws IOException 发生读取、写入或传输错误
     */
    private void copyZipEntry(ZipFile zip, ZipEntry entry, OutputStream out, Limits limits) throws IOException {
        limits.checkBytes(entry.getSize());
        try (CheckedInputStream checkedInputStream = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
            byte[] buffer = new byte[BUFFER_BYTES];
            long size = 0;
            int count;
            while ((count = checkedInputStream.read(buffer)) != -1) {
                limits.consumeBytes(count);
                out.write(buffer, 0, count);
                size += count;
            }
            if (size == 0 || size != entry.getSize() || checkedInputStream.getChecksum().getValue() != entry.getCrc()) {
                throw new IOException("JM ZIP entry does not match its size or checksum");
            }
        }
    }

    /**
     * 判断PDF是否成立。
     *
     * @param path 路径
     * @return PDF是否成立
     * @throws IOException 发生读取、写入或传输错误
     */
    private static boolean isPdf(Path path) throws IOException {
        try (InputStream inputStream = Files.newInputStream(path)) {
            return "%PDF-".equals(new String(inputStream.readNBytes(5), StandardCharsets.US_ASCII));
        }
    }

    /**
     * 打开PDF。
     *
     * @param path 路径
     * @param workspace 工作区
     * @return {@code PD}文档
     * @throws IOException 发生读取、写入或传输错误
     */
    private static PDDocument openPdf(Path path, Path workspace) throws IOException {
        return PDDocument.load(path.toFile(), pdfScratch(workspace));
    }

    /**
     * 返回PDF{@code Scratch}。
     *
     * @param workspace 工作区
     * @return {@code MemoryUsageSetting}
     */
    private static MemoryUsageSetting pdfScratch(Path workspace) {
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(workspace.toFile());
    }

    /**
     * 返回{@code extension}。
     *
     * @param name 用于查找或展示的名称
     * @return {@code extension}文本
     */
    private static String extension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return IMAGE_EXTENSIONS.stream().filter(lower::endsWith).findFirst().orElse(null);
    }

    /**
     * 返回文件名。
     *
     * @param title 标题
     * @param artifactId 成品标识
     * @param format 格式
     * @return 文件名文本
     */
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

        /**
         * 初始化上限持有的状态与依赖。
         *
         * @param maxChapterPages 最大章节{@code Pages}
         * @param maxBytes 允许的最大字节数
         */
        private Limits(int maxChapterPages, long maxBytes) {
            this.maxChapterPages = maxChapterPages;
            this.maxBytes = maxBytes;
        }

        /**
         * 添加章节{@code Pages}。
         *
         * @param count 数量
         */
        private void addChapterPages(int count) {
            if (count == 0) {
                throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID);
            }
            if (count > maxChapterPages) {
                throw new BusinessException(JmComicErrorCode.CHAPTER_PAGE_LIMIT);
            }
            pages = Math.addExact(pages, count);
        }

        /**
         * 校验字节。
         *
         * @param count 数量
         */
        private void checkBytes(long count) {
            if (count > maxBytes - bytes) {
                JmComicErrorCode error = JmComicErrorCode.ARCHIVE_UNPACK_SIZE_LIMIT;
                throw new BusinessException(error, error.getMessage().formatted(maxBytes));
            }
        }

        /**
         * 消费字节。
         *
         * @param count 数量
         */
        private void consumeBytes(long count) {
            checkBytes(count);
            bytes += count;
        }
    }
}
