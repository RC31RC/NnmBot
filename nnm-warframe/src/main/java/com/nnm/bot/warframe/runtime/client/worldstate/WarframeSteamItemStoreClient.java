package com.nnm.bot.warframe.runtime.client.worldstate;

import static com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeSteamItemStoreHttpExchange.BASE_URL;
import static com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeSteamItemStoreHttpExchange.ITEM_STORE_PATH;

import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeSteamItemStoreHttpExchange;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.SteamItemStorePriceDTO;
import com.nnm.bot.warframe.runtime.rawdata.worldstate.SteamItemStorePageRawData;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** 校验 Steam 目录分页与 Warframe 商品标识，并提取国区当前报价。 */
@Component
public class WarframeSteamItemStoreClient {
    /** Steam 当前目录约五百件，大部分刷新只需要一个请求。 */
    private static final int PAGE_SIZE = 600;
    private static final int MAX_PAGES = 4;
    private static final int MAX_ITEMS = PAGE_SIZE * MAX_PAGES;
    private static final Pattern ITEM_URL =
        Pattern.compile(Pattern.quote(BASE_URL + ITEM_STORE_PATH + "/detail/") + "([1-9][0-9]*)/");
    /** 国区 Steam 用两位小数显示 ¥ 金额。日元的 ¥ 整数及其他币种不录入。 */
    private static final Pattern CNY = Pattern.compile("[¥￥]\\s*([0-9]+(?:,[0-9]{3})*\\.[0-9]{2})");

    /** Steam 商店通过应用的 HTTP 工厂执行受限、只读请求。 */
    @Resource
    private WarframeSteamItemStoreHttpExchange warframeSteamItemStoreHttpExchange;

    /**
     * 读取完整目录。任何页验证失败都由调用方保留原快照。
     *
     * @return 本次能确认币种和商品定义的国区报价
     * @throws IllegalStateException 目录不完整、重复或返回格式无效时
     */
    public List<SteamItemStorePriceDTO> prices() {
        List<SteamItemStorePriceDTO> prices = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int total = 0;
        for (int pageIndex = 0; pageIndex < MAX_PAGES; pageIndex++) {
            int offset = seen.size();
            ResponseEntity<SteamItemStorePageRawData> response =
                warframeSteamItemStoreHttpExchange.fetch(offset, PAGE_SIZE);
            SteamItemStorePageRawData page = response.getBody();
            if (!response.getStatusCode().is2xxSuccessful() || page == null || !Boolean.TRUE.equals(page.success())
                || page.start() == null || page.start() != offset || page.totalCount() == null || page.totalCount() < 0
                || page.totalCount() > MAX_ITEMS || page.resultsHtml() == null
                || (offset > 0 && page.totalCount() != total)) {
                throw new IllegalStateException("Steam TennoGen 目录响应无效，HTTP " + response.getStatusCode().value());
            }
            total = page.totalCount();
            List<Element> rows = Jsoup.parseBodyFragment(page.resultsHtml()).select(".item_def_grid_item");
            if ((rows.isEmpty() && offset < total) || rows.size() > PAGE_SIZE || offset + rows.size() > total) {
                throw new IllegalStateException("Steam TennoGen 目录页大小不匹配");
            }
            for (Element row : rows) {
                Element title = row.selectFirst(".item_def_name a");
                Matcher matcher = ITEM_URL.matcher(title == null ? "" : title.attr("href"));
                if (!matcher.matches() || title.text().isBlank() || !seen.add(matcher.group(1))) {
                    throw new IllegalStateException("Steam TennoGen 目录含无效或重复的商品定义");
                }
                Element price = row.selectFirst(".item_def_price");
                if (price == null)
                    continue;
                Element finalPrice = price.selectFirst(".discount_final_price");
                Matcher amount = CNY.matcher((finalPrice == null ? price : finalPrice).text());
                if (amount.matches()) {
                    prices.add(
                        new SteamItemStorePriceDTO(title.text(), new BigDecimal(amount.group(1).replace(",", ""))));
                }
            }
            if (seen.size() == total) {
                if (total > 0 && prices.isEmpty()) {
                    throw new IllegalStateException("Steam TennoGen 目录未返回可验证的国区报价");
                }
                return List.copyOf(prices);
            }
        }
        throw new IllegalStateException("Steam TennoGen 目录超过读取的页数上限");
    }
}
