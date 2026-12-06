package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.messaging.model.BotFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.springframework.util.FileSystemUtils;

/**
 * 命令产生的附件。插件只描述文件；由响应分发器统一清理其拥有的临时目录。
 */
public final class CommandAttachment implements AutoCloseable {

    /** 用户可见文件名。 */
    private final String fileName;
    /** 文件 MIME 类型。 */
    private final String contentType;
    /** 小附件的内存内容。 */
    private final byte[] content;
    /** 大附件的本地文件路径。 */
    private final Path path;
    /** 发送结束后递归清理的临时目录。 */
    private final Path cleanupRoot;

    /**
     * 初始化命令附件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param content 内容
     */
    public CommandAttachment(String fileName, String contentType, byte[] content) {
        this(fileName, contentType, content, null, null);
    }

    /**
     * 初始化命令附件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param content 内容
     * @param path 路径
     * @param cleanupRoot 清理根记录
     */
    private CommandAttachment(String fileName, String contentType, byte[] content, Path path, Path cleanupRoot) {
        if (CharSequenceUtil.isBlank(fileName)) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "fileName must not be blank");
        }
        if (CharSequenceUtil.isBlank(contentType)) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "contentType must not be blank");
        }
        boolean hasContent = ArrayUtil.isNotEmpty(content);
        boolean hasPath = ObjUtil.isNotNull(path);
        if (hasContent == hasPath) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "exactly one of content or path is required");
        }
        if (hasPath && (!Files.isRegularFile(path) || !Files.isReadable(path))) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "attachment path must be a readable regular file: " + path);
        }
        Path normalizedPath = hasPath ? path.toAbsolutePath().normalize() : null;
        Path normalizedRoot = ObjUtil.isNull(cleanupRoot) ? null : cleanupRoot.toAbsolutePath().normalize();
        if (ObjUtil.isNotNull(normalizedRoot) && !normalizedPath.startsWith(normalizedRoot)) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "cleanupRoot must contain attachment path");
        }
        this.fileName = CharSequenceUtil.trim(fileName);
        this.contentType = CharSequenceUtil.trim(contentType).toLowerCase();
        this.content = hasContent ? Arrays.copyOf(content, content.length) : null;
        this.path = normalizedPath;
        this.cleanupRoot = normalizedRoot;
    }

    /**
     * 返回临时文件。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param path 路径
     * @param cleanupRoot 清理根记录
     * @return 命令附件
     */
    public static CommandAttachment temporaryFile(String fileName, String contentType, Path path, Path cleanupRoot) {
        return new CommandAttachment(fileName, contentType, null, path, cleanupRoot);
    }

    /**
     * 返回文件名。
     *
     * @return 文件名文本
     */
    public String fileName() {
        return this.fileName;
    }

    /**
     * 返回内容类型。
     *
     * @return 内容类型文本
     */
    public String contentType() {
        return this.contentType;
    }

    /**
     * 提供可消费的正文。
     *
     * @return 可消费的正文
     */
    public byte[] content() {
        if (ObjUtil.isNull(this.content)) {
            throw new IllegalStateException("attachment content is path-backed");
        }
        return Arrays.copyOf(this.content, this.content.length);
    }

    /**
     * 返回路径。
     *
     * @return 路径
     */
    public Path path() {
        return this.path;
    }

    /**
     * 检查由文件支持是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean pathBacked() {
        return ObjUtil.isNotNull(this.path);
    }

    /**
     * 将当前数据转换为机器人文件。
     *
     * @return 机器人文件
     */
    public BotFile toBotFile() {
        return this.pathBacked() ? new BotFile(this.fileName, this.contentType, this.path)
            : new BotFile(this.fileName, this.contentType, this.content);
    }

    /** 释放命令附件持有的资源。 */
    @Override
    public void close() {
        if (this.cleanupRoot == null)
            return;
        try {
            FileSystemUtils.deleteRecursively(this.cleanupRoot);
        } catch (IOException exception) {
            throw new SystemException(BotChannelErrorCode.FILE_CLEANUP_FAILED, "清理命令临时文件失败: " + this.cleanupRoot,
                exception);
        }
    }
}
