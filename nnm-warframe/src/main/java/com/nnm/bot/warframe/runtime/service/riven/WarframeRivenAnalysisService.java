package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.common.ocr.OcrProfile;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO;

/** 将紫卡 OCR 或文本转换为可审计的结构化分析结果。 */
public interface WarframeRivenAnalysisService {

    /**
     * 统一解析纯文本和带位置的截图识别结果，不将未知字段推断为确定结论。
     *
     * @param ocrTextResult 文字识别。
     * @return 紫卡识别、属性分析与参考数值的展示结果。
     */
    WarframeRivenAnalysisVO analyze(OcrTextResult ocrTextResult);

    /**
     * 准备用本地定义评价 OCR 候选的配置，重复识别共用同一份词条索引。
     *
     * @return 紫卡照片的识别配置
     */
    OcrProfile ocrProfile();
}
