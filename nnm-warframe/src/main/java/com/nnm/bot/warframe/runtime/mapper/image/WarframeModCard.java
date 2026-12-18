package com.nnm.bot.warframe.runtime.mapper.image;

import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialUpgradeDTO;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import java.util.Map;
import java.util.Objects;
import org.jsoup.nodes.Element;

/** 在固定比例的卡面内按容器宽度排版，列表和详情复用同一份满级资料。 */
final class WarframeModCard {
    private static final Map<String, String> POLARITIES = Map.of("AP_ATTACK", "V", "AP_TACTIC", "–", "AP_DEFENSE", "D",
        "AP_POWER", "=", "AP_PRECEPT", "≡", "AP_UMBRA", "U", "AP_WARD", "△");
    private static final String PANEL = "position:absolute;left:50%;transform:translateX(-50%);height:100%;"
        + "top:0;aspect-ratio: .696;container-type:inline-size;text-align:center;color:#fff;"
        + "white-space:normal;letter-spacing:normal;text-shadow:0 1px 2px #000;overflow:hidden;";
    private static final String TEXT = "position:absolute;display:grid;place-items:center;overflow:hidden;"
        + "white-space:normal;overflow-wrap:anywhere;left:6%;width:88%;color:white;";

    private WarframeModCard() {}

    /** 插画和文字分别布局，所有来自资料库的文字均作为纯文本写入。 */
    static void append(Element box, Element image, String frame, String layer, WarframeOfficialRecordReadDTO detail) {
        Element card = box.appendElement("span").attr("style", PANEL);
        card.appendElement("span").attr("style",
            "position:absolute;inset:3% 4% 5%;background:#13151b;" + "border-radius:2% 2% 8% 8%;");
        image.attr("style", image.attr("style") + "top:3%;left:4%;width:92%;height:50%;object-fit:cover");
        card.appendChild(image);
        card.appendElement("span").attr("style", "position:absolute;inset:0;pointer-events:none;" + layer);
        if (detail == null || !(detail.data() instanceof OfficialUpgradeDTO mod))
            return;
        String title = Objects.toString(detail.localizedName(), detail.officialName());
        String effect =
            Objects.toString(WarframeMarketItemMapper.gameDescription(detail), "").replaceFirst("^\\d+ 级效果 · ", "");
        card.attr("title", title + " " + effect);
        label(card, title, "top:53%;height:9%;", 8, 1);
        label(card, effect, "top:62%;height:17%;", 6.6, 3);
        label(card, Objects.toString(mod.getCompatNameZh(), mod.getCompatName()),
            "top:80%;height:6%;background:#060808;border-radius:4cqw;z-index:2;", 5.4, 1);
        if (mod.getFusionLimit() == null)
            return;
        int rank = mod.getFusionLimit().intValue();
        if (mod.getBaseDrain() != null) {
            int base = mod.getBaseDrain().intValue();
            String polarity = POLARITIES.getOrDefault(Objects.toString(mod.getPolarity(), ""), "");
            label(card, (base < 0 ? base - rank : base + rank) + " " + polarity,
                "top:5%;left:71%;width:25%;height:8%;background:#12151cde;border-radius:4cqw 0 0 4cqw;z-index:2;", 7,
                1);
        }
        if (rank > 0 && rank <= 10) {
            int top = switch (frame) {
                case "bronze", "silver", "gold" -> 91;
                default -> 93;
            };
            label(card, "◆".repeat(rank),
                "top:" + top + "%;height:6%;color:#9ceeff;z-index:2;" + "text-shadow:0 0 2cqw #05aeff;", 4, 1);
        }
    }

    /** 按中英文混排长度缩小字号，控制在各自区域内。 */
    private static void label(Element card, String text, String layout, double size, int lines) {
        if (text == null || text.isBlank())
            return;
        double length = text.codePoints().mapToDouble(code -> code < 128 ? .56 : 1).sum();
        double font = lines == 1 ? Math.min(size, 84 / length) : Math.min(size, Math.sqrt(1500 / length));
        card.appendElement("span").attr("style", TEXT + layout + "font:500 " + font + "cqw/1.1 sans-serif").text(text);
    }
}
