package com.nnm.bot.core.plugin.response;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** 每次投递独享校验状态。仅复用同一不可变内存图片的校验，路径资源每次重新检查。 */
final class ReplyResourceValidator {
    private final ReplyProperties replyProperties;
    private final boolean commandReply;
    private final Set<CommandAttachment> verified = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 本次投递的大小和高宽比约束在模板渲染及渠道规划阶段保持一致。 */
    ReplyResourceValidator(ReplyProperties replyProperties, boolean commandReply) {
        this.replyProperties = replyProperties;
        this.commandReply = commandReply;
    }

    /**
     * 检查回复资源是否能按当前发送方式交付。
     *
     * @param resource 资源
     * @param image 图像
     */
    void validate(CommandAttachment resource, boolean image) {
        if (image && verified.contains(resource))
            return;
        try {
            long maximum = image ? replyProperties.getMaxImageBytes() : replyProperties.getMaxFileBytes();
            if (resource.toBotFile().size() > maximum)
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply resource limit exceeded");
            if (image) {
                validateImage(resource, commandReply);
                if (!resource.toBotFile().pathBacked())
                    verified.add(resource);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Reply resource is unavailable", exception);
        }
    }

    /**
     * 读取图片头检查像素与回复比例，避免解码整张图片。
     *
     * @param resource 资源
     * @param commandReply 是否应用命令图片的高宽比上限
     * @throws IOException 发生读取、写入或传输错误
     */
    private void validateImage(CommandAttachment resource, boolean commandReply) throws IOException {
        // 仅探测图像头，不为检查像素数解码整张图片，避免小文件触发巨大像素分配。
        try (InputStream stream = resource.toBotFile().openStream();
            ImageInputStream imageInputStream = ImageIO.createImageInputStream(stream)) {
            if (imageInputStream == null)
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply image is unreadable");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInputStream);
            if (!readers.hasNext())
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply image format is unsupported");
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(imageInputStream, true, true);
                int width = imageReader.getWidth(0);
                int height = imageReader.getHeight(0);
                long pixels = (long)width * height;
                if (pixels <= 0 || pixels > replyProperties.getMaxImagePixels()) {
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                        "Reply image pixel limit exceeded");
                }
                if (commandReply && RenderedCommandImage.exceedsReplyAspectRatio(width, height))
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                        "Command image aspect ratio limit exceeded");
            } finally {
                imageReader.dispose();
            }
        }
    }

}
