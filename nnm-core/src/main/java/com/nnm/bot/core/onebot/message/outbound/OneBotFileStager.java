package com.nnm.bot.core.onebot.message.outbound;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import java.util.Arrays;
import cn.hutool.core.util.ObjUtil;

import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.action.common.ActionData;
import com.mikuac.shiro.enums.ActionPath;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.onebot.constant.OneBotProtocolConstants.ResponseStatus;
import com.nnm.bot.core.onebot.config.OneBotProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 将 NnmBot 文件转换为 OneBot 进程可读取的文件引用。
 */
@Component
public class OneBotFileStager {

    private static final ActionPath UPLOAD_FILE_STREAM = () -> "upload_file_stream";

    @Resource
    private OneBotProperties oneBotProperties;

    /**
     * 返回阶段。
     *
     * @param bot 机器人
     * @param file 文件
     * @return 暂存文件
     * @throws IOException 发生读取、写入或传输错误
     */
    public StagedFile stage(Bot bot, BotFile file) throws IOException {
        long fileSize = file.size();
        if (this.useStreamTransfer(bot)) {
            return this.uploadStream(bot, file, fileSize);
        }
        return this.stageLocalFile(file, fileSize);
    }

    /**
     * 返回阶段本地文件。
     *
     * @param file 文件
     * @param fileSize 文件大小
     * @return 暂存文件
     * @throws IOException 发生读取、写入或传输错误
     */
    private StagedFile stageLocalFile(BotFile file, long fileSize) throws IOException {
        if (file.pathBacked()) {
            return new StagedFile(file.path().toString(), "local-path", fileSize, null);
        }
        Path directory = this.oneBotProperties.getFileStagingDirectory().toAbsolutePath().normalize();
        Files.createDirectories(directory);
        Path temporaryFile = Files.createTempFile(directory, UUID.randomUUID() + "-", safeName(file.fileName()));
        boolean completed = false;
        try {
            Files.write(temporaryFile, file.content());
            completed = true;
            return new StagedFile(temporaryFile.toString(), "local-path", fileSize, temporaryFile);
        } finally {
            if (!completed) {
                Files.deleteIfExists(temporaryFile);
            }
        }
    }

    /**
     * 上传流。
     *
     * @param bot 机器人
     * @param file 文件
     * @param fileSize 文件大小
     * @return 暂存文件
     * @throws IOException 发生读取、写入或传输错误
     */
    private StagedFile uploadStream(Bot bot, BotFile file, long fileSize) throws IOException {
        if (fileSize <= 0L) {
            throw new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "OneBot 不支持发送空文件: " + file.fileName());
        }
        if (fileSize > this.oneBotProperties.getFileStreamMaxBytes()) {
            throw new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "OneBot 分片上传文件超过限制: file="
                + file.fileName() + ", size=" + fileSize + ", max=" + this.oneBotProperties.getFileStreamMaxBytes());
        }

        int chunkSize = this.oneBotProperties.getFileStreamChunkSizeBytes();
        long totalChunksLong = (fileSize + chunkSize - 1L) / chunkSize;
        if (totalChunksLong > Integer.MAX_VALUE) {
            throw new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "OneBot 分片数量超过限制: " + totalChunksLong);
        }

        String streamId = UUID.randomUUID().toString();
        String remoteName = streamId + fileExtension(file.fileName());
        int totalChunks = (int)totalChunksLong;
        int chunkIndex = 0;
        try (InputStream inputStream = file.openStream()) {
            byte[] buffer = new byte[chunkSize];
            int read;
            while ((read = inputStream.readNBytes(buffer, 0, buffer.length)) > 0) {
                Map<String, Object> params = new LinkedHashMap<>();
                params.put("stream_id", streamId);
                params.put("chunk_data",
                    Base64.getEncoder().encodeToString(read == buffer.length ? buffer : Arrays.copyOf(buffer, read)));
                params.put("chunk_index", chunkIndex);
                params.put("total_chunks", totalChunks);
                params.put("file_size", fileSize);
                params.put("filename", remoteName);
                params.put("file_retention", this.oneBotProperties.fileStreamRetentionMillis());
                this.ensureStreamSuccess(bot.customRequest(UPLOAD_FILE_STREAM, params), file, fileSize,
                    "chunk " + chunkIndex + "/" + totalChunks);
                chunkIndex++;
            }
        }

        Map<String, Object> completeParams = new LinkedHashMap<>();
        completeParams.put("stream_id", streamId);
        completeParams.put("is_complete", true);
        ActionData<?> completed = bot.customRequest(UPLOAD_FILE_STREAM, completeParams);
        this.ensureStreamSuccess(completed, file, fileSize, "complete");
        String remotePath = dataText(completed, "file_path");
        if (CharSequenceUtil.isBlank(remotePath)) {
            throw this.streamFailure(file, fileSize, completed, "OneBot 未返回分片合并后的 file_path");
        }
        return new StagedFile(remotePath, "websocket-stream", fileSize, null);
    }

    /**
     * 确认流成功。
     *
     * @param actionData 交互数据
     * @param file 文件
     * @param fileSize 文件大小
     * @param phase {@code phase}
     */
    private void ensureStreamSuccess(ActionData<?> actionData, BotFile file, long fileSize, String phase) {
        if (ObjUtil.isNull(actionData) || !ResponseStatus.fromCode(actionData.getStatus()).isSuccess()
            || (ObjUtil.isNotNull(actionData.getRetCode()) && actionData.getRetCode() != 0)) {
            throw this.streamFailure(file, fileSize, actionData,
                "phase=" + phase + "; 远端 OneBot 需要支持 NapCat upload_file_stream");
        }
    }

    /**
     * 返回流失败。
     *
     * @param file 文件
     * @param fileSize 文件大小
     * @param result 当前操作使用的交互数据
     * @param detail 明细
     * @return 系统异常
     */
    private SystemException streamFailure(BotFile file, long fileSize, ActionData<?> result, String detail) {
        return new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "OneBot 远程文件分片上传失败: file=" + file.fileName()
            + ", size=" + fileSize + ", result=" + result + ", detail=" + detail);
    }

    /**
     * 检查{@code use}流传输是否满足条件。
     *
     * @param bot 机器人
     * @return 检查通过时返回 true
     */
    private boolean useStreamTransfer(Bot bot) {
        return switch (this.oneBotProperties.getFileTransferMode()) {
            case STREAM -> true;
            case LOCAL_PATH -> false;
            case AUTO -> !isLoopback(bot);
        };
    }

    /**
     * 判断{@code Loopback}是否成立。
     *
     * @param bot 机器人
     * @return {@code Loopback}是否成立
     */
    private static boolean isLoopback(Bot bot) {
        WebSocketSession webSocketSession = bot.getSession();
        URI uri = ObjUtil.isNull(webSocketSession) ? null : webSocketSession.getUri();
        String host = ObjUtil.isNull(uri) ? null : uri.getHost();
        if (CharSequenceUtil.isBlank(host)) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return "localhost".equals(normalized) || "::1".equals(normalized) || normalized.startsWith("127.");
    }

    /**
     * 返回数据文本。
     *
     * @param result 当前操作使用的交互数据
     * @param name 用于查找或展示的名称
     * @return 数据文本文本
     */
    private static String dataText(ActionData<?> result, String name) {
        if (ObjUtil.isNull(result) || !(result.getData() instanceof Map<?, ?> data)) {
            return null;
        }
        Object value = data.get(name);
        return ObjUtil.isNull(value) ? null : value.toString();
    }

    /**
     * 返回安全名称。
     *
     * @param fileName 文件名
     * @return 安全名称文本
     */
    private static String safeName(String fileName) {
        return fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    /**
     * 返回文件{@code Extension}。
     *
     * @param fileName 文件名
     * @return 文件{@code Extension}文本
     */
    private static String fileExtension(String fileName) {
        String safeName = safeName(fileName);
        int separator = safeName.lastIndexOf('.');
        if (separator < 0 || separator == safeName.length() - 1) {
            return "";
        }
        return safeName.substring(separator);
    }

    public record StagedFile(String uploadReference, String transferMode, long fileSize,
        Path cleanupPath) implements AutoCloseable {

        /**
         * 释放暂存文件持有的资源。
         *
         * @throws IOException 发生读取、写入或传输错误
         */
        @Override
        public void close() throws IOException {
            if (ObjUtil.isNotNull(cleanupPath)) {
                Files.deleteIfExists(cleanupPath);
            }
        }
    }
}
