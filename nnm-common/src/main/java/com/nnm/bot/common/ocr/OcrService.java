package com.nnm.bot.common.ocr;

/** 将图像输入转换为识别文本的 OCR 能力端口。 */
public interface OcrService {

    /**
     * 识别图像中的文字。
     *
     * @param image 编码后的图像字节
     * @return 合并文本及逐行识别结果
     */
    default OcrTextResult recognize(byte[] image) {
        return recognize(image, new OcrProfile(candidate -> 0, Integer.MAX_VALUE, 0, false, OcrProfile.NO_REVIEW));
    }

    /**
     * 根据业务评分选择识别结果，可在达到要求时停止增强识别。
     *
     * @param image 编码后的图像字节
     * @param profile 局部识别和不访问远程服务的结果评分
     * @return 首个达到要求的候选，或所有尝试中业务评分最高的候选
     */
    OcrTextResult recognize(byte[] image, OcrProfile profile);
}
