package com.risk.dshr.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * 元数据导入文件上传配置。
 *
 * 默认单文件最大 10 MB。
 * 可通过 dsh.metadata-import.max-file-size 配置调整。
 */
@Configuration
public class MetadataImportMultipartConfig {

    private static final long DEFAULT_MAX_FILE_SIZE =
            10L * 1024 * 1024;

    private static final long REQUEST_EXTRA_SIZE =
            1024L * 1024;

    @Bean
    public MultipartConfigElement multipartConfigElement(
            @Value("${dsh.metadata-import.max-file-size:"
                    + DEFAULT_MAX_FILE_SIZE + "}")
            long maxFileSize
    ) {
        if (maxFileSize <= 0) {
            throw new IllegalArgumentException(
                    "元数据导入文件大小限制必须大于0"
            );
        }

        MultipartConfigFactory factory =
                new MultipartConfigFactory();

        factory.setMaxFileSize(DataSize.ofBytes(maxFileSize));

        factory.setMaxRequestSize(
                DataSize.ofBytes(maxFileSize + REQUEST_EXTRA_SIZE)
        );

        return factory.createMultipartConfig();
    }
}
