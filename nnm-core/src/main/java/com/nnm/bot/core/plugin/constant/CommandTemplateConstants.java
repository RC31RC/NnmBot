package com.nnm.bot.core.plugin.constant;

import java.util.UUID;
import java.util.regex.Pattern;

/** 群组回复主题的固定数据约定。 */
public final class CommandTemplateConstants {
    /** 对应初始化 SQL 中的默认主题，创建逻辑群组时绑定。 */
    public static final long DEFAULT_THEME_ID = 1L;
    /** 命令模板可选的用法说明变量。 */
    public static final String COMMAND_USAGE_VARIABLE = "commandUsage";
    /** 已发布模板位图的稳定只读地址前缀。 */
    public static final String PUBLIC_ASSET_PATH = "/api/bot-template-assets";
    /** 对象列表及公开地址使用统一的小写 UUID 文本。 */
    public static final Pattern PUBLIC_ASSET_ID = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    /** 离线发布的不可变素材只允许 WebP 和 PNG。 */
    public static final Pattern BUILT_IN_ASSET_FILE = Pattern.compile("[a-z][a-z0-9_-]{0,79}\\.(?:webp|png)");
    public static final String ASSET_VERSION = "[0-9a-f]{12}";
    /** 公开图片的请求路径，浏览器在 CSS 解码阶段也使用此表达式。 */
    public static final String PUBLIC_ASSET_PATH_PATTERN = PUBLIC_ASSET_PATH
        + "/(?:[1-9][0-9]*/" + PUBLIC_ASSET_ID.pattern() + "|built-in/" + BUILT_IN_ASSET_FILE.pattern() + ")";
    /** 供渲染层识别完整的相对图片地址。 */
    public static final String PUBLIC_ASSET_URI_PATTERN = PUBLIC_ASSET_PATH
        + "/(?:[1-9][0-9]*/" + PUBLIC_ASSET_ID.pattern() + "|built-in/" + BUILT_IN_ASSET_FILE.pattern()
        + "\\?v=" + ASSET_VERSION + ")";
    /** 社区资料跨主题复用，不能指向可随主题删除的上传图片。 */
    public static final Pattern BUILT_IN_ASSET_URI =
        Pattern.compile(PUBLIC_ASSET_PATH + "/built-in/" + BUILT_IN_ASSET_FILE.pattern() + "\\?v=" + ASSET_VERSION);

    /** @return 适合写入模板和管理响应的主题图片 URI。 */
    public static String assetUri(long themeId, UUID assetId) {
        return PUBLIC_ASSET_PATH + "/" + themeId + "/" + assetId;
    }

    /** 此类型通过静态成员使用，无需创建实例。 */
    private CommandTemplateConstants() {}
}
