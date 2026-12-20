package com.lmscrm.config;

import com.lmscrm.service.LocalStorageService;
import com.lmscrm.service.S3StorageService;
import com.lmscrm.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean
    StorageService storageService(StorageProperties props) {
        if (props.s3().enabled()) {
            log.info("Storing uploaded materials in S3 bucket '{}'", props.s3().bucket());
            return new S3StorageService(props.s3());
        }
        log.info("Storing uploaded materials on local disk in {}", props.location());
        return new LocalStorageService(props.location());
    }
}
