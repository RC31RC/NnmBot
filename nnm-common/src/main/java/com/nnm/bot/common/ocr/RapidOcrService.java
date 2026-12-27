package com.nnm.bot.common.ocr;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import com.benjaminwan.ocrlibrary.OcrResult;
import com.benjaminwan.ocrlibrary.Point;
import com.benjaminwan.ocrlibrary.TextBlock;
import com.nnm.bot.common.ocr.OcrTextResult.TextRegion;
import com.nnm.bot.common.config.ocr.OcrProperties;
import com.nnm.bot.common.concurrent.BoundedTaskExecutor;
import com.nnm.bot.common.constant.OcrErrorCode;
import com.nnm.bot.common.constant.ComputationErrorCode;
import com.nnm.bot.common.error.BusinessException;
import io.github.mymonstercat.Model;
import io.github.mymonstercat.ocr.InferenceEngine;
import io.github.mymonstercat.ocr.config.ParamConfig;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorConvertOp;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.awt.image.RescaleOp;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

/**
 * RapidOCR 适配层。模型和 native 库只在第一次识别时加载，避免影响普通启动。
 */
@Service
@Slf4j
public class RapidOcrService implements OcrService {

    /** 仅用于业务要求的细字复核，不放宽普通识别的置信度。 */
    private static final float DETAIL_BOX_SCORE = 0.5F;
    /** 模型输入留白，单位为像素。 */
    private static final int INPUT_PADDING_PIXELS = 50;
    /** 灰度增强的固定对比度增益与亮度偏置。 */
    private static final float CONTRAST_GAIN = 1.35F;
    private static final float BRIGHTNESS_BIAS = -20F;

    private final ReentrantLock inferenceLock = new ReentrantLock();
    private volatile InferenceEngine engine;

    /** 控制 OCR 输入尺寸、识别行为和资源预算。 */
    @Resource
    private OcrProperties ocrProperties;
    /** 对实际识别计算限流并限定队列等待时长。 */
    @Resource(name = "ocrTaskExecutor")
    private BoundedTaskExecutor taskExecutor;

    /**
     * 校验请求大小，在限流执行器中识别图片。
     *
     * @param image 图像
     * @param ocrProfile 识别策略
     * @return OCR文本结果
     */
    @Override
    public OcrTextResult recognize(byte[] image, OcrProfile ocrProfile) {
        if (!this.ocrProperties.isEnabled()) {
            throw new BusinessException(OcrErrorCode.DISABLED);
        }
        if (ArrayUtil.isEmpty(image)) {
            throw new BusinessException(OcrErrorCode.IMAGE_REQUIRED);
        }
        if (image.length > this.ocrProperties.getMaxInputBytes()) {
            throw new BusinessException(OcrErrorCode.IMAGE_BYTES_TOO_LARGE,
                OcrErrorCode.IMAGE_BYTES_TOO_LARGE.formatLimit(image.length, this.ocrProperties.getMaxInputBytes()));
        }

        return taskExecutor.execute(() -> recognizeImage(image, ocrProfile));
    }

    /**
     * 按原图、局部增强、锐化顺序识别，达标后按需复核。
     *
     * @param image 图像
     * @param profile 识别策略
     * @return OCR文本结果
     */
    private OcrTextResult recognizeImage(byte[] image, OcrProfile profile) {
        DecodedImage decoded = decodeAndValidate(image);
        BufferedImage bufferedImage = decoded.pixels();
        try (TemporaryImage temporary = new TemporaryImage(Files.createTempFile("nnmbot-ocr-", ".png"))) {
            OcrCandidate best =
                recognizeOriginal(bufferedImage, temporary.path(), profile.enlargeSmallInput(), createConfig());
            int bestScore = profile.score().applyAsInt(best.toTextResult());
            if (!ocrProperties.isEnhancedRecognition())
                return checkedResult(best, decoded, 0);
            if (bestScore >= profile.acceptScore())
                return reviewCandidate(checkedResult(best, decoded, 0), bufferedImage, temporary.path(), profile,
                    decoded, 0);

            BufferedImage region = portraitRegion(bufferedImage, profile.portraitCropStart());
            try {
                // 竖图压到同一边长后文字容易过小，优先让卡面局部获得完整的检测分辨率。
                OcrCandidate second =
                    region == bufferedImage ? recognizeEnhanced(createContrastVariant(bufferedImage), temporary.path())
                        : recognizeVariant(region, temporary.path(), createConfig());
                int top = bufferedImage.getHeight() - region.getHeight();
                int secondScore = profile.score().applyAsInt(second.toTextResult());
                if (secondScore >= profile.acceptScore())
                    return reviewCandidate(checkedResult(second, decoded, top), region, temporary.path(), profile,
                        decoded, top);

                OcrCandidate third = recognizeEnhanced(createSharpenedVariant(region), temporary.path());
                int thirdScore = profile.score().applyAsInt(third.toTextResult());
                if (thirdScore >= profile.acceptScore())
                    return reviewCandidate(checkedResult(third, decoded, top), region, temporary.path(), profile,
                        decoded, top);

                OcrCandidate partial = preferred(best, bestScore, second, secondScore);
                OcrCandidate selected = preferred(partial, Math.max(bestScore, secondScore), third, thirdScore);
                return checkedResult(selected, decoded, selected == best ? 0 : top);
            } finally {
                if (region != bufferedImage)
                    region.flush();
            }
        } catch (IOException exception) {
            throw new SystemException(OcrErrorCode.TEMPORARY_FILE_FAILED, "OCR 临时图片处理失败", exception);
        } finally {
            bufferedImage.flush();
        }
    }

    /** 各轮达标时仅对有疑点的结果复核一次。用未锐化的相同区域复读，保持裁切偏移一致。 */
    private OcrTextResult reviewCandidate(OcrTextResult original, BufferedImage region, Path temporary,
        OcrProfile profile, DecodedImage decoded, int top) {
        Predicate<OcrTextResult> acceptDetail = profile.detailReview().check(original);
        if (acceptDetail == null)
            return original;
        // 阈值只在本次复读生效。复读失败或内容不一致时保留已读结果。
        ParamConfig detailConfig = createConfig();
        detailConfig.setBoxScoreThresh(Math.min(DETAIL_BOX_SCORE, ocrProperties.getBoxScoreThreshold()));
        try {
            OcrCandidate detail = recognizeOriginal(region, temporary, true, detailConfig);
            if (detail.text().length() <= ocrProperties.getMaxResultCharacters()) {
                OcrTextResult reviewed = checkedResult(detail, decoded, top);
                if (acceptDetail.test(reviewed))
                    return reviewed;
            }
        } catch (IOException | SystemException failure) {
            log.warn("OCR 细字复核失败，保留已识别结果", failure);
        }
        return original;
    }

    /** 在长边及像素上限内放大小图的细字，并将识别坐标还原到原图。 */
    private OcrCandidate recognizeOriginal(BufferedImage image, Path temporaryFile, boolean enlarge, ParamConfig config)
        throws IOException {
        if (!enlarge)
            return recognizeVariant(image, temporaryFile, config);
        int longestSide = Math.max(image.getWidth(), image.getHeight());
        double scale = Math.min(ocrProperties.getMaxSideLength() / (double)longestSide,
            Math.sqrt(ocrProperties.getMaxImagePixels() / ((double)image.getWidth() * image.getHeight())));
        if (scale <= 1)
            return recognizeVariant(image, temporaryFile, config);

        int width = (int)Math.floor(image.getWidth() * scale);
        int height = (int)Math.floor(image.getHeight() * scale);
        BufferedImage enlarged = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = enlarged.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        try {
            return recognizeVariant(enlarged, temporaryFile, config)
                .withOriginalCoordinates(image.getWidth() / (double)width, image.getHeight() / (double)height, 0);
        } finally {
            enlarged.flush();
        }
    }

    /**
     * 截取竖版图片中供 OCR 优先尝试的内容区域。
     *
     * @param source 业务输入中的带缓冲的图像
     * @param cropStart {@code crop}起点
     * @return 带缓冲的图像
     */
    private static BufferedImage portraitRegion(BufferedImage source, double cropStart) {
        if (cropStart == 0 || source.getHeight() < source.getWidth() * 1.35)
            return source;
        int top = (int)(source.getHeight() * cropStart);
        return source.getSubimage(0, top, source.getWidth(), source.getHeight() - top);
    }

    /**
     * 返回优先采用的。
     *
     * @param left 左侧参与运算的值
     * @param leftScore 左侧分数
     * @param right 右侧参与运算的值
     * @param rightScore 右侧分数
     * @return OCR候选
     */
    private static OcrCandidate preferred(OcrCandidate left, int leftScore, OcrCandidate right, int rightScore) {
        if (leftScore == rightScore)
            return OcrCandidate.best(left, right);
        return leftScore > rightScore ? left : right;
    }

    /**
     * 对多个图像变体分别识别，再择优输出文本。
     *
     * @param image 图像
     * @param temporaryFile 临时文件
     * @return OCR候选
     * @throws IOException 发生读取、写入或传输错误
     */
    private OcrCandidate recognizeEnhanced(BufferedImage image, Path temporaryFile) throws IOException {
        try {
            return recognizeVariant(image, temporaryFile, createConfig());
        } finally {
            image.flush();
        }
    }

    /**
     * 检查识别结果长度，并保留评估文本可信度所需的信息。
     *
     * @param candidate 候选
     * @return OCR文本结果
     */
    private OcrTextResult checkedResult(OcrCandidate candidate, DecodedImage decoded, int top) {
        if (candidate.text().length() > ocrProperties.getMaxResultCharacters())
            throw new BusinessException(ComputationErrorCode.RESULT_TOO_LARGE);
        if (top == 0 && decoded.width() == decoded.pixels().getWidth())
            return candidate.toTextResult();
        return candidate.withOriginalCoordinates(decoded.width() / (double)decoded.pixels().getWidth(),
            decoded.height() / (double)decoded.pixels().getHeight(), top).toTextResult();
    }

    /**
     * 读取输入图像，并在完整解码前检查格式和像素预算。
     *
     * @param image 图像
     * @return 带缓冲的图像
     */
    DecodedImage decodeAndValidate(byte[] image) {
        try (ImageInputStream imageInputStream = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            if (ObjUtil.isNull(imageInputStream)) {
                throw new BusinessException(OcrErrorCode.INVALID_IMAGE);
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInputStream);
            if (!readers.hasNext()) {
                throw new BusinessException(OcrErrorCode.INVALID_IMAGE);
            }
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(imageInputStream, true, true);
                int width = imageReader.getWidth(0);
                int height = imageReader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new BusinessException(OcrErrorCode.INVALID_IMAGE);
                }
                long pixels = (long)width * height;
                if (pixels > ocrProperties.getMaxImagePixels())
                    throw new BusinessException(OcrErrorCode.IMAGE_PIXELS_TOO_LARGE,
                        OcrErrorCode.IMAGE_PIXELS_TOO_LARGE.formatLimit(pixels, ocrProperties.getMaxImagePixels()));
                // 先校验原始像素数。为后续局部识别保留双倍线性分辨率，避免对整幅大图再建立多份 RGB 副本。
                double side = 2.0 * ocrProperties.getMaxSideLength();
                int stride = Math.max(1, (int)Math.ceil(Math.sqrt(pixels) / side));
                ImageReadParam parameters = imageReader.getDefaultReadParam();
                parameters.setSourceSubsampling(stride, stride, 0, 0);
                return new DecodedImage(imageReader.read(0, parameters), width, height);
            } finally {
                imageReader.dispose();
            }
        } catch (IOException exception) {
            throw new BusinessException(OcrErrorCode.INVALID_IMAGE, exception);
        }
    }

    /**
     * 返回{@code recognize}变体。
     *
     * @param image 图像
     * @param temporaryFile 临时文件
     * @return OCR候选
     * @throws IOException 发生读取、写入或传输错误
     */
    private OcrCandidate recognizeVariant(BufferedImage image, Path temporaryFile, ParamConfig config)
        throws IOException {
        if (!ImageIO.write(image, "png", temporaryFile.toFile())) {
            throw new SystemException(OcrErrorCode.TEMPORARY_FILE_FAILED, "无法将 OCR 图片转换为 PNG");
        }
        OcrResult ocrResult;
        this.inferenceLock.lock();
        try {
            ocrResult = this.engine().runOcr(temporaryFile.toString(), config);
        } catch (RuntimeException exception) {
            // 只在第三方引擎调用边界转换，其他输入失败不经过此处。
            throw new SystemException(OcrErrorCode.RECOGNITION_FAILED, "OCR 引擎执行失败", exception);
        } finally {
            this.inferenceLock.unlock();
        }
        return OcrCandidate.from(ocrResult);
    }

    /**
     * 创建配置。
     *
     * @return {@code Param}
     */
    private ParamConfig createConfig() {
        ParamConfig paramConfig = ParamConfig.getDefaultConfig();
        paramConfig.setPadding(INPUT_PADDING_PIXELS);
        paramConfig.setMaxSideLen(this.ocrProperties.getMaxSideLength());
        paramConfig.setBoxScoreThresh(this.ocrProperties.getBoxScoreThreshold());
        paramConfig.setBoxThresh(this.ocrProperties.getBoxThreshold());
        paramConfig.setUnClipRatio(this.ocrProperties.getUnClipRatio());
        paramConfig.setMostAngle(true);
        return paramConfig;
    }

    /**
     * 创建{@code Contrast}变体。
     *
     * @param source 业务输入中的带缓冲的图像
     * @return 带缓冲的图像
     */
    static BufferedImage createContrastVariant(BufferedImage source) {
        BufferedImage grayscale =
            new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        new ColorConvertOp(ColorSpace.getInstance(ColorSpace.CS_GRAY), null).filter(source, grayscale);
        BufferedImage contrasted =
            new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        new RescaleOp(CONTRAST_GAIN, BRIGHTNESS_BIAS, null).filter(grayscale, contrasted);
        grayscale.flush();
        return contrasted;
    }

    /**
     * 创建{@code Sharpened}变体。
     *
     * @param source 业务输入中的带缓冲的图像
     * @return 带缓冲的图像
     */
    static BufferedImage createSharpenedVariant(BufferedImage source) {
        BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        BufferedImage sharpened = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        float[] matrix = {0F, -1F, 0F, -1F, 5F, -1F, 0F, -1F, 0F};
        new ConvolveOp(new Kernel(3, 3, matrix), ConvolveOp.EDGE_NO_OP, null).filter(rgb, sharpened);
        rgb.flush();
        return sharpened;
    }

    /**
     * 返回引擎。
     *
     * @return {@code Inference}引擎
     */
    private InferenceEngine engine() {
        if (ObjUtil.isNull(this.engine)) {
            this.engine = InferenceEngine.getInstance(Model.ONNX_PPOCR_V4);
        }
        return this.engine;
    }

    private record TemporaryImage(Path path) implements AutoCloseable {
        /**
         * 按临时图像的所有权释放底层图像资源。
         *
         * @throws IOException 发生读取、写入或传输错误
         */
        @Override
        public void close() throws IOException {
            Files.deleteIfExists(path);
        }
    }

    /** 原图尺寸用于把降采样和局部识别的文本框还原到输入图片。 */
    record DecodedImage(BufferedImage pixels, int width, int height) {
    }

    private record OcrCandidate(String text, List<String> lines, List<TextRegion> regions, double confidence) {

        /**
         * 使用给定数据构造OCR候选。
         *
         * @param result 当前操作使用的OCR结果
         * @return OCR候选
         */
        private static OcrCandidate from(OcrResult result) {
            if (ObjUtil.isNull(result)) {
                return new OcrCandidate("", List.of(), List.of(), 0D);
            }
            String rawText = CharSequenceUtil.trim(CharSequenceUtil.nullToEmpty(result.getStrRes()).replace("\r", ""));
            List<String> lines = Arrays.stream(rawText.split("\n")).map(CharSequenceUtil::trim)
                .filter(CharSequenceUtil::isNotBlank).toList();
            String text = String.join("\n", lines);
            List<TextBlock> blocks = CollUtil.emptyIfNull(result.getTextBlocks());
            List<TextRegion> regions =
                blocks.stream().filter(block -> block != null && CharSequenceUtil.isNotBlank(block.getText())
                    && CollUtil.isNotEmpty(block.getBoxPoint())).map(OcrCandidate::region).toList();
            return new OcrCandidate(text, lines, regions, confidence(blocks));
        }

        /** 保留文本块位置，供需要恢复表格或物品格的命令使用。 */
        private static TextRegion region(TextBlock block) {
            List<Point> points = block.getBoxPoint();
            int left = points.stream().mapToInt(Point::getX).min().orElseThrow();
            int top = points.stream().mapToInt(Point::getY).min().orElseThrow();
            int right = points.stream().mapToInt(Point::getX).max().orElseThrow();
            int bottom = points.stream().mapToInt(Point::getY).max().orElseThrow();
            return new TextRegion(block.getText().replace("\r", "").strip(), left, top, right, bottom);
        }

        /**
         * 从识别候选中选择优先使用的文本结果。
         *
         * @param left 左侧参与运算的值
         * @param right 右侧参与运算的值
         * @return OCR候选
         */
        private static OcrCandidate best(OcrCandidate left, OcrCandidate right) {
            if (right.confidence > left.confidence) {
                return right;
            }
            if (Double.compare(right.confidence, left.confidence) == 0 && right.text.length() > left.text.length()) {
                return right;
            }
            return left;
        }

        /**
         * 计算或读取{@code confidence}。
         *
         * @param blocks 内容块
         * @return {@code confidence}
         */
        private static double confidence(List<TextBlock> blocks) {
            if (CollUtil.isEmpty(blocks)) {
                return 0D;
            }
            double score = 0D;
            int count = 0;
            for (TextBlock block : blocks) {
                if (ObjUtil.isNull(block) || CharSequenceUtil.isBlank(block.getText())) {
                    continue;
                }
                score += block.getBoxScore() * 0.45D + average(block.getCharScores()) * 0.55D;
                count++;
            }
            return count == 0 ? 0D : score / count;
        }

        /**
         * 汇总已识别文本块的平均置信度。
         *
         * @param scores {@code scores}
         * @return {@code average}
         */
        private static double average(float[] scores) {
            if (ArrayUtil.isEmpty(scores)) {
                return 0D;
            }
            double total = 0D;
            for (float score : scores) {
                total += score;
            }
            return total / scores.length;
        }

        /**
         * 将当前数据转换为文本结果。
         *
         * @return OCR文本结果
         */
        private OcrTextResult toTextResult() {
            return new OcrTextResult(this.text, this.lines, this.regions);
        }

        /** 对每个文本框恢复原图边界，便于业务按位置取回同一格。 */
        private OcrCandidate withOriginalCoordinates(double horizontalScale, double verticalScale, int top) {
            List<TextRegion> mapped = regions.stream()
                .map(region -> new TextRegion(region.text(), (int)Math.floor(region.left() * horizontalScale),
                    (int)Math.floor((region.top() + top) * verticalScale),
                    (int)Math.ceil(region.right() * horizontalScale),
                    (int)Math.ceil((region.bottom() + top) * verticalScale)))
                .toList();
            return new OcrCandidate(text, lines, mapped, confidence);
        }
    }
}
