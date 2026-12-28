package com.nnm.bot;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.system.ApplicationHome;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 聚合后端模块并启用缓存和本地调度。 */
@SpringBootApplication
@EnableCaching
@EnableScheduling
public class NnmBotApplication {

    /**
     * 启动 Spring Boot 应用。
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(NnmBotApplication.class);
        File source = new ApplicationHome(NnmBotApplication.class).getSource();
        application.setDefaultProperties(Map.of("logging.file.path", defaultLogDirectory(source).toString()));
        application.run(args);
    }

    /** 可执行 JAR 按实际文件定位日志。开发时从类目录启动，沿用工作目录，显式配置优先。 */
    static Path defaultLogDirectory(File source) {
        if (source != null && source.isFile())
            return source.toPath().toAbsolutePath().resolveSibling("logs");
        return Path.of("logs");
    }
}
