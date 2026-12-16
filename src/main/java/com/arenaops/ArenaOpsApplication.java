package com.arenaops;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ArenaOps · 游戏运营与对局治理平台
 * 启动类：内嵌 Tomcat，静态资源与后端同源部署，单 jar 运行。
 */
@SpringBootApplication
@MapperScan("com.arenaops.mapper")
@EnableAsync
@EnableScheduling
public class ArenaOpsApplication {

    public static void main(String[] args) {
        SpringApplication.run(ArenaOpsApplication.class, args);
    }
}
