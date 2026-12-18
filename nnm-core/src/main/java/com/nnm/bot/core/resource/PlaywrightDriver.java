package com.nnm.bot.core.resource;

import com.microsoft.playwright.Playwright;
import java.util.Map;

/** 为截图引擎打开预装的 Playwright 驱动。 */
public final class PlaywrightDriver {
    private static final String SKIP_DOWNLOAD = "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD";

    private PlaywrightDriver() {
    }

    /** 仅使用预装的浏览器，不下载额外内核。调用者负责关闭驱动。 */
    public static Playwright open() {
        return Playwright.create(new Playwright.CreateOptions().setEnv(Map.of(SKIP_DOWNLOAD, "1")));
    }
}
