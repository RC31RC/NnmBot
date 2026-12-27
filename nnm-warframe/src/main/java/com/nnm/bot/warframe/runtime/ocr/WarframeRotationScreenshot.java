package com.nnm.bot.warframe.runtime.ocr;

import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 一张裁剪后的轮换截图。只接受独立名称行和明确的数值，图片不能指定工具、轮次、楼层或执行确认。 */
public final class WarframeRotationScreenshot {
    private static final Pattern SPACES = Pattern.compile("(?U)\\s+");
    private static final Pattern QUANTITY = Pattern.compile("^(?:[0-9]+[x×]|[x×][0-9]+)|[x×][0-9]+$");
    private static final Pattern PERCENT = Pattern.compile("\\+?([0-9]{2}(?:\\.[0-9]{1,2})?)[%％]");
    private static final Pattern ELEMENT = Pattern.compile(Arrays.stream(WarframeValenceElement.values())
        .map(WarframeValenceElement::getLabel).map(Pattern::quote).collect(Collectors.joining("|", "^(?:", ")[:：]?")));
    private final Set<String> names;
    private final List<String> lines;

    /** 每行只保留名称比对和单武器加成校验所需的文字。 */
    public WarframeRotationScreenshot(OcrTextResult result) {
        List<String> source = result.regions().isEmpty() ? result.lines()
            : result.regions().stream().map(OcrTextResult.TextRegion::text).toList();
        lines = source.stream().map(WarframeRotationScreenshot::normalize).filter(line -> !line.isBlank()).toList();
        names = lines.stream().map(line -> QUANTITY.matcher(line).replaceAll("")).collect(Collectors.toSet());
    }

    /** 忽略 OCR 分词空白和英文大小写，禁止按子串或近似字猜测。 */
    public boolean containsName(String candidate) {
        return candidate != null && !candidate.isBlank() && names.contains(normalize(candidate));
    }

    /** 去除空格后一个文字框不能同时代表两件不同商品。 */
    public List<String> matchDistinctOffers(List<String> candidates) {
        List<String> matched = candidates.stream().filter(this::containsName).toList();
        BusinessAssert.isTrue(
            matched.stream().map(WarframeRotationScreenshot::normalize).distinct().count() == matched.size(),
            WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
        return matched;
    }

    /** 元素必须有明确的中文标注，纯图标不能猜测。 */
    public String weaponElement() {
        List<
            String> elements =
                Arrays.stream(WarframeValenceElement.values()).map(WarframeValenceElement::getLabel)
                    .filter(label -> lines.stream().anyMatch(line -> line.equals(label)
                        || line.startsWith(label) && PERCENT.matcher(ELEMENT.matcher(line).replaceFirst("")).matches()))
                    .toList();
        BusinessAssert.isTrue(elements.size() == 1, WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        return elements.getFirst();
    }

    /** 多个百分数无法确认归属时拒绝整张图，取值范围仍由原商人服务校验。 */
    public BigDecimal weaponPercent() {
        List<String> values = lines.stream().filter(line -> line.contains("%") || line.contains("％")).toList();
        BusinessAssert.isTrue(values.size() == 1, WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        Matcher percent = PERCENT.matcher(ELEMENT.matcher(values.getFirst()).replaceFirst(""));
        BusinessAssert.isTrue(percent.matches(), WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        return new BigDecimal(percent.group(1));
    }

    /** 统一处理文字框和目录中的空白。 */
    private static String normalize(String text) {
        return SPACES.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
