package com.asher.haiwu.health;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * haiwu-health：独占 schema haiwu_health。
 */
@SpringBootApplication(scanBasePackages = "com.asher.haiwu")
@MapperScan("com.asher.haiwu.health.mapper")
@EnableFeignClients(basePackages = "com.asher.haiwu.client")
public class HaiwuHealthApplication {

    public static void main(String[] args) {
        SpringApplication.run(HaiwuHealthApplication.class, args);
    }
}
