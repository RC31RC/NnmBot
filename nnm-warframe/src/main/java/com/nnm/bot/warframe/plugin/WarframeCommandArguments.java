package com.nnm.bot.warframe.plugin;

import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Warframe 命令中由分页语法确认的数字参数。 */
public final class WarframeCommandArguments {
    private static final Pattern SEPARATOR = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern NUMBER_TOKEN = Pattern.compile("-?[0-9]+");

    /** 提取页码。名称和数字可能混淆时，按命令规定的位置读取数字。 */
    public static PagedInput page(String input, BareNumber bareNumber) {
        return pageFromWords(words(input), bareNumber);
    }

    /** 仅按空白分词，允许有名称歧义的命令先保护完整名称。 */
    public static List<String> words(String input) {
        return SEPARATOR.splitAsStream(input == null ? "" : input).filter(word -> !word.isBlank()).toList();
    }

    /** 只对独立词段提取页码，已合并的名称不再拆开。 */
    public static PagedInput pageFromWords(List<String> tokens, BareNumber bareNumber) {
        List<String> words = new ArrayList<>(tokens);
        String page = null;
        boolean hasPagePosition = words.size() > 1 || (!words.isEmpty() && bareNumber == BareNumber.SUFFIX_OR_SINGLE);
        if (bareNumber != BareNumber.NONE && hasPagePosition && NUMBER_TOKEN.matcher(words.getLast()).matches()) {
            page = words.removeLast();
        } else if (bareNumber == BareNumber.ANY && words.size() > 1) {
            List<String> numericWords = words.stream().filter(word -> NUMBER_TOKEN.matcher(word).matches()).toList();
            if (numericWords.size() == 1) {
                page = numericWords.getFirst();
                words.remove(page);
            }
        }
        int parsedPage = page == null ? 1 : page.startsWith("-") ? 0 : readPageNumber(page);
        return new PagedInput(List.copyOf(words), parsedPage);
    }

    /** 分离出的关键词词段及页码，页码为 0 表示可识别但不合法的参数。 */
    public record PagedInput(List<String> words, int page) {
        /** @return 保留原顺序的完整关键词。 */
        public String keyword() {
            return String.join(" ", words);
        }
    }

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeCommandArguments() {}

    /**
     * 读取已通过 ASCII 数字校验的页码，超出 int 范围时沿用末页处理。
     *
     * @param digits 命令分页参数中已通过校验的十进制数字
     * @return 页码，超出范围时为 Integer.MAX_VALUE
     */
    public static int readPageNumber(String digits) {
        long page = 0;
        for (int index = 0; index < digits.length(); index++) {
            page = page * 10 + digits.charAt(index) - '0';
            if (page > Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
        }
        return (int)page;
    }
}
