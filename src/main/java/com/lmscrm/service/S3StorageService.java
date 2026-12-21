package com.lmscrm.service;

import com.lmscrm.config.StorageProperties;
import com.lmscrm.domain.StoredFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Stores uploaded files in S3-compatible object storage (Cloudflare R2, AWS S3, Backblaze B2, MinIO...).
 * Browsers upload and download straight from the bucket with short-lived signed links,
 * so large files never pass through the app (Vercel limits request and response bodies to 4.5 MB).
 */
public class S3StorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(S3StorageService.class);
    private static final String PREFIX = "materials/";
    private static final Duration LINK_TTL = Duration.ofMinutes(15);

    private final String bucket;
    private final S3Client s3;
    private final S3Presigner presigner;

    public S3StorageService(StorageProperties.S3 cfg) {
        this.bucket = cfg.bucket();
        Region region = Region.of(cfg.region() == null || cfg.region().isBlank() ? "auto" : cfg.region());
        AwsCredentialsProvider creds = cfg.accessKey() == null || cfg.accessKey().isBlank()
                ? DefaultCredentialsProvider.builder().build()
                : StaticCredentialsProvider.create(AwsBasicCredentials.create(cfg.accessKey(), cfg.secretKey()));
        boolean custom = cfg.endpoint() != null && !cfg.endpoint().isBlank();
        S3Configuration s3cfg = S3Configuration.builder().pathStyleAccessEnabled(custom).build();

        var client = S3Client.builder().region(region).credentialsProvider(creds).serviceConfiguration(s3cfg);
        var pre = S3Presigner.builder().region(region).credentialsProvider(creds).serviceConfiguration(s3cfg);
        if (custom) {
            client.endpointOverride(URI.create(cfg.endpoint()));
            pre.endpointOverride(URI.create(cfg.endpoint()));
        }
        this.s3 = client.build();
        this.presigner = pre.build();
        ensureBucket();
    }

    /** Creates the bucket on first start, and lets browsers upload to it directly (CORS). Never blocks startup. */
    private void ensureBucket() {
        try {
            s3.headBucket(b -> b.bucket(bucket));
            return;
        } catch (NoSuchBucketException e) {
            // create it below
        } catch (S3Exception e) {
            if (e.statusCode() != 404) {
                log.warn("Could not check bucket '{}': {}", bucket, e.getMessage());
                return;
            }
        } catch (RuntimeException e) {
            log.warn("Could not reach file storage for bucket '{}': {}", bucket, e.getMessage());
            return;
        }
        try {
            s3.createBucket(b -> b.bucket(bucket));
            log.info("Created bucket '{}'", bucket);
        } catch (RuntimeException e) {
            log.warn("Could not create bucket '{}': {}", bucket, e.getMessage());
            return;
        }
        try {
            s3.putBucketCors(b -> b.bucket(bucket).corsConfiguration(c -> c.corsRules(CORSRule.builder()
                    .allowedOrigins("*").allowedMethods("PUT", "GET").allowedHeaders("*").maxAgeSeconds(3600).build())));
        } catch (RuntimeException e) {
            log.warn("Could not set CORS on bucket '{}' (browser uploads may fail until it is set): {}", bucket, e.getMessage());
        }
    }

    @Override
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Please choose a file to upload.");
        String stored = StorageService.newStoredName(file.getOriginalFilename());
        try (InputStream in = file.getInputStream()) {
            s3.putObject(b -> b.bucket(bucket).key(PREFIX + stored).contentType(file.getContentType()),
                    RequestBody.fromInputStream(in, file.getSize()));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save file", e);
        }
        return stored;
    }

    @Override
    public boolean directUpload() { return true; }

    @Override
    public DirectUpload prepareDirectUpload(String originalFileName, String contentType) {
        String stored = StorageService.newStoredName(originalFileName);
        String type = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        var signed = presigner.presignPutObject(p -> p.signatureDuration(LINK_TTL)
                .putObjectRequest(o -> o.bucket(bucket).key(PREFIX + stored).contentType(type)));
        return new DirectUpload(stored, signed.url().toString());
    }

    @Override
    public long sizeOf(String storedName) {
        if (!StorageService.isValidStoredName(storedName)) return -1;
        try {
            return s3.headObject(b -> b.bucket(bucket).key(PREFIX + storedName)).contentLength();
        } catch (NoSuchKeyException e) {
            return -1;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return -1;
            throw e;
        }
    }

    @Override
    public ResponseEntity<?> download(StoredFile m) {
        String name = m.getOriginalFileName() == null ? "material" : m.getOriginalFileName();
        String disposition = ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString();
        var signed = presigner.presignGetObject(p -> p.signatureDuration(LINK_TTL)
                .getObjectRequest(o -> o.bucket(bucket).key(PREFIX + m.getStoredFileName())
                        .responseContentDisposition(disposition)
                        .responseContentType(m.getContentType() == null ? "application/octet-stream" : m.getContentType())));
        return ResponseEntity.status(302)
                .header(HttpHeaders.LOCATION, signed.url().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    @Override
    public void delete(String storedName) {
        try {
            s3.deleteObject(b -> b.bucket(bucket).key(PREFIX + storedName));
        } catch (S3Exception ignored) {
            // A missing file should not block deleting its database row.
        }
    }
}
