package com.srikar.claims.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.s3.S3Client;

import java.nio.file.Path;

@Configuration
public class StorageConfig {

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
    public DocumentStorage localDocumentStorage(@Value("${app.storage.local-dir}") String dir) {
        return new LocalDocumentStorage(Path.of(dir));
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
    public S3Client s3Client() {
        return S3Client.create(); // region + credentials from the environment (ECS task role)
    }

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
    public DocumentStorage s3DocumentStorage(S3Client s3Client, @Value("${app.storage.s3-bucket}") String bucket) {
        return new S3DocumentStorage(s3Client, bucket);
    }
}
