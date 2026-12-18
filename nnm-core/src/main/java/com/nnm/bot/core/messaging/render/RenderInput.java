package com.nnm.bot.core.messaging.render;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.nnm.bot.common.constant.ComputationErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.messaging.exception.BotImageRenderException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/** 一次限长序列化形成的只读快照。摘要与工作线程使用相同字节，保留模板依赖的遍历顺序。 */
public final class RenderInput {
    private final byte[] json;

    private RenderInput(byte[] json) {
        this.json = json;
    }

    /** 使用调用方独享的摘要器，不向外暴露底层数组。 */
    public String digest(MessageDigest digest) {
        return HexFormat.of().formatHex(digest.digest(json));
    }

    /** 在工作线程恢复独立变量，避免等待超时后与调用方共享可变对象。 */
    public Map<String, Object> read(ObjectMapper objectMapper) throws IOException {
        return objectMapper.readValue(json, new TypeReference<>() {});
    }

    /**
     * 在写入时限制变量 JSON 大小，避免先分配超限缓冲区。
     *
     * @param data 模板变量
     * @param limit 最大序列化字节数
     * @return 变量 JSON 字节
     */
    public static RenderInput capture(ObjectMapper objectMapper, Map<String, Object> data, int limit) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream() {
            @Override
            public void write(byte[] bytes, int offset, int length) {
                if (length > limit - count)
                    throw new BusinessException(ComputationErrorCode.INPUT_TOO_LARGE);
                super.write(bytes, offset, length);
            }

            @Override
            public void write(int value) {
                if (count >= limit)
                    throw new BusinessException(ComputationErrorCode.INPUT_TOO_LARGE);
                super.write(value);
            }
        }) {
            objectMapper.writer().without(SerializationFeature.WRAP_EXCEPTIONS).writeValue(byteArrayOutputStream,
                data);
            return new RenderInput(byteArrayOutputStream.toByteArray());
        } catch (IOException exception) {
            throw new BotImageRenderException("序列化渲染数据失败", exception);
        }
    }
}
