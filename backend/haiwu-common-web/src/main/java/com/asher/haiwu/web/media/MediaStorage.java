package com.asher.haiwu.web.media;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/** S3 兼容客户端；凭据仅从环境/外置配置注入，不使用 MinIO 专有 API。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "haiwu.media.enabled", havingValue = "true")
public class MediaStorage {
    @Bean(destroyMethod = "close")
    public S3Client mediaS3Client(
        @Value("${haiwu.media.endpoint}") String endpoint,
        @Value("${haiwu.media.access-key}") String accessKey,
        @Value("${haiwu.media.secret-key}") String secretKey) {
        return S3Client.builder().endpointOverride(URI.create(endpoint))
            .region(Region.US_EAST_1).forcePathStyle(true)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
            .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(8))
                .apiCallAttemptTimeout(Duration.ofSeconds(4)))
            .build();
    }
}
