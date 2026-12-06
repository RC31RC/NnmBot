package com.nnm.bot.common.config.ocr;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** OCR 输入、图像尺寸和识别精度限制。 */
@ConfigurationProperties(prefix = "nnm.system.ocr")
public class OcrProperties {

    /** 是否允许调用 OCR 引擎。 */
    private boolean enabled = true;
    /** 输入文件最大字节数。 */
    private long maxInputBytes = 8L * 1024 * 1024;
    /** 输入图像最大像素数。 */
    private long maxImagePixels = 25_000_000L;
    /** 单次识别允许返回的最大字符数。 */
    private int maxResultCharacters = 32768;
    /** 是否启用增强识别流程。 */
    private boolean enhancedRecognition = true;
    /** 送入识别引擎前图像允许的最大边长，单位为像素。 */
    private int maxSideLength = 960;
    /** 检测框置信度阈值，取值范围为 (0, 1]。 */
    private float boxScoreThreshold = 0.6F;
    /** 文本框检测阈值，取值范围为 (0, 1]。 */
    private float boxThreshold = 0.3F;
    /** 文本框扩张比例，必须大于 0。 */
    private float unClipRatio = 2.5F;

    /**
     * 判断启用是否成立。
     *
     * @return 启用是否成立
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 更新启用。
     *
     * @param enabled 启用
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 读取最大输入字节数。
     *
     * @return 最大输入字节数
     */
    public long getMaxInputBytes() {
        return maxInputBytes;
    }

    /**
     * 更新最大输入字节数。
     *
     * @param maxInputBytes 最大输入字节数
     */
    public void setMaxInputBytes(long maxInputBytes) {
        this.maxInputBytes = maxInputBytes;
    }

    /**
     * 读取最大像素数。
     *
     * @return 最大像素数
     */
    public long getMaxImagePixels() {
        return maxImagePixels;
    }

    /**
     * 读取最大结果字符数。
     *
     * @return 最大结果字符数
     */
    public int getMaxResultCharacters() {
        return maxResultCharacters;
    }

    /**
     * 更新最大结果字符数。
     *
     * @param maxResultCharacters 最大结果字符数
     */
    public void setMaxResultCharacters(int maxResultCharacters) {
        this.maxResultCharacters = maxResultCharacters;
    }

    /**
     * 更新最大像素数。
     *
     * @param maxImagePixels 最大像素数
     */
    public void setMaxImagePixels(long maxImagePixels) {
        this.maxImagePixels = maxImagePixels;
    }

    /**
     * 判断{@code enhancedRecognition}是否成立。
     *
     * @return {@code enhancedRecognition}是否成立
     */
    public boolean isEnhancedRecognition() {
        return enhancedRecognition;
    }

    /**
     * 更新{@code enhancedRecognition}。
     *
     * @param enhancedRecognition {@code enhancedRecognition}
     */
    public void setEnhancedRecognition(boolean enhancedRecognition) {
        this.enhancedRecognition = enhancedRecognition;
    }

    /**
     * 读取最长边长度。
     *
     * @return 最长边长度
     */
    public int getMaxSideLength() {
        return maxSideLength;
    }

    /**
     * 更新最长边长度。
     *
     * @param maxSideLength 最长边长度
     */
    public void setMaxSideLength(int maxSideLength) {
        this.maxSideLength = maxSideLength;
    }

    /**
     * 读取检测框置信度阈值。
     *
     * @return 检测框置信度阈值
     */
    public float getBoxScoreThreshold() {
        return boxScoreThreshold;
    }

    /**
     * 更新检测框置信度阈值。
     *
     * @param boxScoreThreshold 检测框置信度阈值
     */
    public void setBoxScoreThreshold(float boxScoreThreshold) {
        this.boxScoreThreshold = boxScoreThreshold;
    }

    /**
     * 读取检测框阈值。
     *
     * @return 检测框阈值
     */
    public float getBoxThreshold() {
        return boxThreshold;
    }

    /**
     * 更新检测框阈值。
     *
     * @param boxThreshold 检测框阈值
     */
    public void setBoxThreshold(float boxThreshold) {
        this.boxThreshold = boxThreshold;
    }

    /**
     * 读取 OCR 检测框从文字区域向外扩展的比例。
     *
     * @return 扩框比例
     */
    public float getUnClipRatio() {
        return unClipRatio;
    }

    /**
     * 更新扩框比例。
     *
     * @param unClipRatio 扩框比例
     */
    public void setUnClipRatio(float unClipRatio) {
        this.unClipRatio = unClipRatio;
    }

    /** 拒绝无效资源上限或识别阈值，避免运行期才暴露配置错误。 */
    @PostConstruct
    void validate() {
        if (this.maxInputBytes <= 0 || this.maxImagePixels <= 0 || this.maxSideLength <= 0
            || this.maxResultCharacters < 1) {
            throw new IllegalStateException("nnm.system.ocr image limits must be positive");
        }
        if (this.boxScoreThreshold <= 0 || this.boxScoreThreshold > 1 || this.boxThreshold <= 0 || this.boxThreshold > 1
            || this.unClipRatio <= 0) {
            throw new IllegalStateException("nnm.system.ocr recognition thresholds are invalid");
        }
    }
}
