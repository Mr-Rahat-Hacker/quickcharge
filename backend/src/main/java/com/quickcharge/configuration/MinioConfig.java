package com.quickcharge.configuration;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfig {

    private static final Logger log = LoggerFactory.getLogger(MinioConfig.class);

    @Value("${quickcharge.minio.enabled:true}")
    private boolean enabled;

    @Value("${quickcharge.minio.endpoint:http://localhost:9000}")
    private String endpoint;

    @Value("${quickcharge.minio.access-key:quickcharge_minio}")
    private String accessKey;

    @Value("${quickcharge.minio.secret-key:qc_dev_minio_secret_change_me}")
    private String secretKey;

    @Value("${quickcharge.minio.bucket-documents:quickcharge-documents}")
    private String documentsBucket;

    @Value("${quickcharge.minio.bucket-stations:quickcharge-stations}")
    private String stationsBucket;

    @Value("${quickcharge.minio.bucket-invoices:quickcharge-invoices}")
    private String invoicesBucket;

    @Bean
    public MinioClient minioClient() {
        MinioClient client = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
        if (enabled) {
            try {
                ensureBucket(client, documentsBucket);
                ensureBucket(client, stationsBucket);
                ensureBucket(client, invoicesBucket);
            } catch (Exception e) {
                log.warn("MinIO bucket initialization deferred (will retry on upload): {}", e.getMessage());
            }
        }
        return client;
    }

    private void ensureBucket(MinioClient client, String bucket) throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("Created MinIO bucket: {}", bucket);
        }
    }
}
