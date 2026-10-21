package com.asher.haiwu.shop;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * haiwu-shop：独占 schema haiwu_shop。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.shop.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
public class HaiwuShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuShopApplication.class, args);
    }
}
