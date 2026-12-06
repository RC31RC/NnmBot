package com.nnm.bot.core.jmcomic.service.impl;

import java.math.BigInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 按目录中的章节序号、页码自然排序，不使用网络完成顺序或 ZIP 写入顺序。 */
final class JmPageOrder {
    private static final Pattern PART = Pattern.compile("\\d+|\\D+");

    /** 此类型通过静态成员使用，无需创建实例。 */
    private JmPageOrder() {}

    /**
     * 计算或读取{@code compare}。
     *
     * @param left 左侧比较值
     * @param right 右侧比较值
     * @return 左侧较小、相等、较大时分别返回负数、零、正数
     */
    static int compare(String left, String right) {
        String[] a = left.replace('\\', '/').split("/");
        String[] b = right.replace('\\', '/').split("/");
        for (int index = 0; index < Math.min(a.length, b.length); index++) {
            int order = comparePart(a[index], b[index]);
            if (order != 0)
                return order;
        }
        return Integer.compare(a.length, b.length);
    }

    /**
     * 比较部分。
     *
     * @param left 左侧比较值
     * @param right 右侧比较值
     * @return {@code compare}部分
     */
    private static int comparePart(String left, String right) {
        Matcher a = PART.matcher(left);
        Matcher b = PART.matcher(right);
        while (a.find() && b.find()) {
            String x = a.group();
            String y = b.group();
            int order = Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0))
                ? new BigInteger(x).compareTo(new BigInteger(y)) : x.compareToIgnoreCase(y);
            if (order != 0)
                return order;
        }
        int length = Integer.compare(left.length(), right.length());
        return length != 0 ? length : left.compareTo(right);
    }
}
