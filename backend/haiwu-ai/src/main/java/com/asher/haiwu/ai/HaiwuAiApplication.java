package com.asher.haiwu.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * haiwu-ai：独占 schema haiwu_ai。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.ai.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
public class HaiwuAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuAiApplication.class, args);
    }
}
