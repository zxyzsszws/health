package com.asher.haiwu.community;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * haiwu-community：独占 schema haiwu_community。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.community.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
public class HaiwuCommunityApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuCommunityApplication.class, args);
    }
}
