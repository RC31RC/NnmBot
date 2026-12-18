package com.nnm.bot.core.jmcomic.constant;

import com.nnm.bot.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 漫画下载、文件暂存和 PDF 转换的稳定错误码。 */
public enum JmComicErrorCode implements ErrorCode {

    DISABLED(409, "JM 下载功能未启用", HttpStatus.CONFLICT), BUSY(409, "已有 JM 下载任务正在执行，请稍后再试", HttpStatus.CONFLICT),
    INVALID_ALBUM_ID(400, "JM 漫画 ID 格式不正确", HttpStatus.BAD_REQUEST),
    INVALID_CHAPTER_NUMBER(400501, "JM 章节序号须从 1 开始", HttpStatus.BAD_REQUEST),
    CHAPTER_NUMBER_OUT_OF_RANGE(404503, "JM 章节序号超出作品目录范围，请先查询目录", HttpStatus.NOT_FOUND),
    CATALOG_PAGE_OUT_OF_RANGE(404504, "JM 目录没有这一页，请从第 1 页查询", HttpStatus.NOT_FOUND),
    CHAPTER_PAGE_LIMIT(413, "JM 单章页数超过系统限制", HttpStatus.CONTENT_TOO_LARGE),
    DOWNLOAD_TOO_LARGE(413, "JM 漫画下载内容超过系统限制", HttpStatus.CONTENT_TOO_LARGE),
    DOWNLOAD_QUEUE_INTERRUPTED(502501, "JM 下载任务在排队等待时被中断", HttpStatus.BAD_GATEWAY),
    UPSTREAM_UNAVAILABLE(502502, "JM 上游暂时无法访问", HttpStatus.BAD_GATEWAY),
    ARCHIVE_UNAVAILABLE(502503, "JM 上游未提供此编号的整包下载", HttpStatus.BAD_GATEWAY),
    CHAPTER_DOWNLOAD_FAILED(502504, "JM 章节 %s 的整包下载失败", HttpStatus.BAD_GATEWAY),
    ARCHIVE_ACCESS_DENIED(502513, "JM 文件服务器拒绝了整包下载（HTTP 403），请稍后再试", HttpStatus.BAD_GATEWAY),
    ARCHIVE_HTTP_FAILED(502514, "JM 文件服务器响应异常（HTTP %d）", HttpStatus.BAD_GATEWAY),
    PAGE_LIST_INVALID(502515, "JM 未提供可用的章节图片清单", HttpStatus.BAD_GATEWAY),
    PAGE_DOWNLOAD_FAILED(502516, "JM 章节 %s 第 %d 页下载失败，未生成文件", HttpStatus.BAD_GATEWAY),
    AUTHENTICATION_REQUIRED(502506, "JM 整包接口需要有效的上游账号", HttpStatus.BAD_GATEWAY),
    ARCHIVE_INVALID(502507, "JM 上游返回的整包文件无法读取", HttpStatus.BAD_GATEWAY),
    DUPLICATE_CHAPTER_ARCHIVE(502508, "JM 章节 %s 与其他章节返回同一整包，无法确认作品完整性", HttpStatus.BAD_GATEWAY),
    CATALOG_RESPONSE_INVALID(502511, "JM 上游未返回有效的查询结果", HttpStatus.BAD_GATEWAY),
    TEMP_WORKSPACE_FAILED(500501, "JM 临时目录处理失败", HttpStatus.INTERNAL_SERVER_ERROR),
    ALBUM_LINK_UNAVAILABLE(502512, "JM 整部 ZIP 下载链接暂时无法生成，请稍后再试", HttpStatus.BAD_GATEWAY),
    ALBUM_RESPONSE_MISSING(502505, "JM 上游未返回漫画信息", HttpStatus.BAD_GATEWAY),
    PDF_OUTPUT_TOO_LARGE(413503, "生成的 PDF 大小为 %d 字节，超过限制 %d 字节", HttpStatus.CONTENT_TOO_LARGE),
    IMAGE_PIXEL_LIMIT(422501, "图片像素超过限制", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGE_FORMAT_INVALID(422502, "无法识别图片格式", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGE_FILE_UNREADABLE(422503, "图片文件不存在或不可读", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGE_READ_FAILED(422504, "无法读取图片", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGE_DIMENSIONS_INVALID(422505, "图片尺寸无效", HttpStatus.UNPROCESSABLE_ENTITY),
    ARCHIVE_ENTRY_LIMIT(413507, "JM 整本压缩包文件项过多", HttpStatus.CONTENT_TOO_LARGE),
    WHOLE_STREAM_SIZE_LIMIT(413508, "JM 整本文件超过下载大小限制 %d 字节", HttpStatus.CONTENT_TOO_LARGE),
    ARCHIVE_UNPACK_SIZE_LIMIT(413509, "JM 整本压缩包解压后超过大小限制 %d 字节", HttpStatus.CONTENT_TOO_LARGE);

    private final int code;
    private final String message;
    private final HttpStatus status;

    /**
     * 构造JM错误码，保留错误定位所需的信息。
     *
     * @param code 协议或业务定义中的编码
     * @param message 消息
     * @param status 状态
     */
    JmComicErrorCode(int code, String message, HttpStatus status) {
        this.code = code;
        this.message = message;
        this.status = status;
    }

    /**
     * 读取编码。
     *
     * @return 编码
     */
    @Override
    public int getCode() {
        return this.code;
    }

    /**
     * 读取消息。
     *
     * @return 消息文本
     */
    @Override
    public String getMessage() {
        return this.message;
    }

    /**
     * 读取状态。
     *
     * @return HTTP状态
     */
    @Override
    public HttpStatus getStatus() {
        return this.status;
    }
}
