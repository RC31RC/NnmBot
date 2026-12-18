package com.nnm.bot.warframe.runtime.mapper.image;

import com.nnm.bot.core.render.TemplateImageDecorator;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketFrameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketArtDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialItemFrameDTO;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeItemFrameService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;

/** 优先展示唯一关联的市场成图，仅为缺少成图的游戏素材补框。 */
@Component
@Slf4j
public class WarframeItemFrameDecorator implements TemplateImageDecorator {
    private static final String MARKET_ART = "https://warframe.market/static/assets/items/";
    private static final String ORIGINAL = "data-nnm-original-src";
    private static final String ARCANE = "/Interface/Icons/CosmeticEnhancers/Arcanes/Projections/";
    private static final String CARD = "/Interface/Cards/Images/";
    private static final String RUNES = "/Interface/Icons/ImmortalRunes/";
    private static final String ANTIVIRUS = "/Interface/Icons/Antivirus/";
    private static final String LAYER = "position:absolute;inset:0;pointer-events:none;";
    private static final Map<String, String> METALS =
        Map.of("COMMON", "bronze", "UNCOMMON", "silver", "RARE", "gold", "LEGENDARY", "legendary");
    private static final Map<String,
        String> FINISHES = Map.of("bronze", "sepia(.82) saturate(2.3) hue-rotate(-19deg) brightness(.99)", "silver",
            "brightness(1.23)", "gold", "sepia(1) saturate(2.45) brightness(1.16)", "legendary",
            "brightness(1.47) saturate(.5) contrast(1.07)");

    /** 卡面素材和唯一市场版本由官方资料服务统一选择。 */
    @Resource
    private WarframeItemFrameService warframeItemFrameService;
    /** 使用与货币图标一致的社区映射和对象存储地址。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /** 仅替换匹配的 img 源码，避免重新序列化页面导致其他样式或 SVG 变化。 */
    @Override
    public String decorate(String html) {
        if (!html.contains(ARCANE) && !isCard(html) && !html.contains(MARKET_ART))
            return html;
        try {
            Document document = Jsoup.parse(html, "", Parser.htmlParser().setTrackPosition(true));
            Map<String, List<OfficialItemFrameDTO>> arcaneIndex =
                html.contains(ARCANE) ? warframeItemFrameService.arcaneFrames() : Map.of();
            Map<String, List<OfficialItemFrameDTO>> modIndex =
                isCard(html) ? warframeItemFrameService.modFrames() : Map.of();
            Map<String, String> assets = new HashMap<>();
            StringBuilder output = new StringBuilder();
            Map<Element, OfficialItemFrameDTO> selected = new LinkedHashMap<>();
            WarframeMarketArtDTO market = warframeItemFrameService.marketFrames();
            for (Element image : document.select("img[src]")) {
                String url = image.attr("src");
                String game = market.originals().get(url);
                if (game != null && (game.contains(ARCANE) || isCard(game)) && !image.hasAttr(ORIGINAL)
                    && image.sourceRange().isTracked()) {
                    selected.put(image, null);
                    continue;
                }
                boolean arcane = url.contains(ARCANE);
                if ((!arcane && !isCard(url)) || url.contains("/OmegaMod")
                    || image.closest("[data-item-frame]") != null)
                    continue;
                List<OfficialItemFrameDTO> options = (arcane ? arcaneIndex : modIndex).get(url);
                OfficialItemFrameDTO item = selectItem(image, options, market.listings().keySet());
                if (item != null && image.sourceRange().isTracked())
                    selected.put(image, item);
            }
            List<String> keys = selected.values().stream()
                .filter(item -> item != null && isCard(item.iconUrl()) && marketIcon(item, market) == null)
                .map(OfficialItemFrameDTO::bkey).distinct().toList();
            Map<String, WarframeOfficialRecordReadDTO> details =
                keys.isEmpty() ? Map.of() : warframeItemFrameService.modDetails(keys);
            int offset = 0;
            for (Map.Entry<Element, OfficialItemFrameDTO> entry : selected.entrySet()) {
                Element image = entry.getKey();
                OfficialItemFrameDTO item = entry.getValue();
                String complete = item == null ? null : marketIcon(item, market);
                int start = image.sourceRange().start().pos();
                int end = image.sourceRange().end().pos();
                if (item == null) {
                    output.append(html, offset, start)
                        .append(image.clone().attr(ORIGINAL, market.originals().get(image.attr("src"))).outerHtml());
                } else if (complete != null) {
                    // 直接保留原模板的图片尺寸和样式，避免浏览器再下载底图、上下框及底座。
                    output.append(html, offset, start)
                        .append(image.clone().attr("src", complete).attr(ORIGINAL, item.iconUrl()).outerHtml());
                } else {
                    boolean arcane = item.iconUrl().contains(ARCANE);
                    String frame = frameFor(item);
                    if (frame == null)
                        continue;
                    String layer = layer(arcane, frame, assets);
                    if (layer == null)
                        continue;
                    output.append(html, offset, start)
                        .append(wrap(image, arcane, frame, layer, details.get(item.bkey().toLowerCase(Locale.ROOT))));
                }
                offset = end;
            }
            return offset == 0 ? html : output.append(html, offset, html.length()).toString();
        } catch (RuntimeException failure) {
            log.warn("外框资料读取失败，本次模板保留原图", failure);
            return html;
        }
    }

    /** 只处理游戏卡面，完整市场图片不再叠框。 */
    private static boolean isCard(String url) {
        return url.contains(CARD) || url.contains(RUNES) || url.contains(ANTIVIRUS);
    }

    /** 只接受已关联且不同于原始游戏插画的市场完整图。 */
    private static String marketIcon(OfficialItemFrameDTO officialItemFrameDTO, WarframeMarketArtDTO market) {
        OfficialMarketFrameDTO listing = market.listings().get(officialItemFrameDTO.bkey());
        String url = listing == null ? null : listing.iconUrl();
        return url != null && url.startsWith("https://") && !url.equals(officialItemFrameDTO.iconUrl()) ? url : null;
    }

    /** 特殊系列有独立的配套贴图。 */
    static String frameFor(OfficialItemFrameDTO officialItemFrameDTO) {
        String url = officialItemFrameDTO.iconUrl();
        if (url.contains("/Galvanized/"))
            return "galvanized";
        if (url.contains("/DualSource/"))
            return "amalgam";
        if (url.contains("/Perculiars/"))
            return "peculiar";
        return METALS.get(officialItemFrameDTO.rarity());
    }

    /** 共用插画时仅在当前物品附近查找版本名，歧义未消除则保留原图。 */
    static OfficialItemFrameDTO selectItem(Element image, List<OfficialItemFrameDTO> options, Set<String> traded) {
        if (options == null || options.isEmpty())
            return null;
        if (options.size() == 1)
            return options.getFirst();
        String url = image.attr("src");
        Element node = image;
        for (int depth = 0; node != null && depth < 5; depth++, node = node.parent()) {
            if (node.is("body,html")
                || node.select("img[src]").stream().filter(other -> url.equals(other.attr("src"))).limit(2).count() > 1)
                break;
            String text = WarframeNameNormalizer.item(image.attr("alt") + " " + node.text());
            int longest = 0;
            List<OfficialItemFrameDTO> matches = new ArrayList<>();
            for (OfficialItemFrameDTO row : options) {
                for (String name : new String[] {row.localizedName(), row.officialName()}) {
                    String key = WarframeNameNormalizer.item(name);
                    if (key.isBlank() || !text.contains(key))
                        continue;
                    if (key.length() > longest) {
                        longest = key.length();
                        matches.clear();
                    }
                    if (key.length() == longest && !matches.contains(row))
                        matches.add(row);
                }
            }
            if (matches.size() == 1)
                return matches.getFirst();
            if (!matches.isEmpty()) {
                List<OfficialItemFrameDTO> listed =
                    matches.stream().filter(row -> traded.contains(row.bkey())).toList();
                return listed.size() == 1 ? listed.getFirst() : null;
            }
        }
        return null;
    }

    /** 赋能仅给金属底座调色，MOD 使用配套的上下边框。缺映射时保留原图。 */
    private String layer(boolean arcane, String frame, Map<String, String> assets) {
        if (arcane) {
            String base = assets.computeIfAbsent("frame-arcane-base", warframeCommunityCatalogService::imageUrl);
            return base == null ? null
                : "background:url('" + base + "') center/134% auto no-repeat;filter:" + FINISHES.get(frame);
        }
        String role = "frame-mod-" + frame;
        String top = assets.computeIfAbsent(role + "-top", warframeCommunityCatalogService::imageUrl);
        String bottom = assets.computeIfAbsent(role + "-bottom", warframeCommunityCatalogService::imageUrl);
        if (top == null || bottom == null)
            return null;
        // 特殊系列的原始贴图包含两侧透明留白，底框也有额外的下边距。
        boolean wide = frame.equals("amalgam") || frame.equals("galvanized") || frame.equals("peculiar");
        String upper = wide ? "center top/174% 28%" : "center top/100% 17%";
        String lower = wide ? "center 119%/174% 48%" : "center bottom/100% 34%";
        return "z-index:1;background:url('" + top + "') " + upper + " no-repeat,url('" + bottom + "') " + lower
            + " no-repeat";
    }

    /** 外层沿用缩略图尺寸，绝对定位装饰层不参与行高计算。 */
    private static String wrap(Element source, boolean arcane, String frame, String layer,
        WarframeOfficialRecordReadDTO detail) {
        Element image = source.clone();
        Element box = new Element("span").attr("data-item-frame", frame);
        boolean hero = source.parent().hasClass("market-item-art");
        boolean thumb = image.hasClass("thumb") && !hero && !source.parent().hasClass("art");
        if (thumb) {
            box.addClass("thumb");
        }
        image.removeClass("thumb");
        box.attr("style", "position:relative;display:inline-block;vertical-align:middle;flex:none;"
            + (thumb ? "" : "width:100%;height:100%;") + "padding:0;background:transparent;isolation:isolate");
        image.attr("style", image.attr("style") + ";display:block;position:absolute;padding:0;border:0;"
            + "border-radius:0;background:transparent;");
        if (arcane) {
            box.appendElement("span").attr("aria-hidden", "true").attr("style", LAYER + layer);
            image.attr("style", image.attr("style") + "inset:13% 18% 23%;width:64%;height:64%;object-fit:contain");
            box.appendChild(image);
        } else {
            if (hero)
                box.attr("data-mod-card", "").appendElement("style")
                    .append(".market-item-art:has(>[data-mod-card]){inline-size:clamp(112px,16vw,168px);"
                        + "aspect-ratio: .696;padding:0;background:transparent;border:0}");
            WarframeModCard.append(box, image, frame, layer, detail);
        }
        return box.outerHtml();
    }
}
