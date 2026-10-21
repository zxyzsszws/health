package com.asher.haiwu.user;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * haiwu-user：独占 schema haiwu_user。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.user.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
public class HaiwuUserApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuUserApplication.class, args);
    }
}
