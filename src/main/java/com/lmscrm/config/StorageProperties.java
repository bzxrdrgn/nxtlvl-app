package com.lmscrm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where uploaded learning materials are stored.
 * Local disk by default; S3-compatible object storage (Cloudflare R2, AWS S3, ...) when {@code app.storage.s3.bucket} is set.
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String location, S3 s3) {
    public StorageProperties {
        if (location == null || location.isBlank()) location = "./data/uploads";
        if (s3 == null) s3 = new S3(null, null, null, null, null);
    }

    /**
     * endpoint is only needed for non-AWS providers, e.g. https://ACCOUNT_ID.r2.cloudflarestorage.com.
     * When only an endpoint is given (as Neon's Vercel integration does with AWS_ENDPOINT_URL_S3), the bucket
     * defaults to "nxtlvl-materials" and is created on first start.
     */
    public record S3(String bucket, String region, String endpoint, String accessKey, String secretKey) {
        public static final String DEFAULT_BUCKET = "nxtlvl-materials";

        public S3 {
            if ((bucket == null || bucket.isBlank()) && endpoint != null && !endpoint.isBlank()) bucket = DEFAULT_BUCKET;
        }

        public boolean enabled() { return bucket != null && !bucket.isBlank(); }
    }
}
