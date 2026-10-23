package com.asher.haiwu.shop;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * haiwu-shop：独占 schema haiwu_shop。
 *
 * <p>{@code @EnableScheduling} 只为 §5.6 的超时关单任务（{@code OrderTimeoutJob}）——该任务每分钟
 * 扫一次 {@code pending_pay} 且已过期的订单，关单并回补库存与积分。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.shop.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
@EnableScheduling
public class HaiwuShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuShopApplication.class, args);
    }
}
