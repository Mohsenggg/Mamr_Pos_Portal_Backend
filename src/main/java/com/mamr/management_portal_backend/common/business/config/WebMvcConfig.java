package com.mamr.management_portal_backend.common.business.config;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, ProductStatus.class, ProductStatus::fromValue);
        registry.addConverter(String.class, ProductType.class, ProductType::fromValue);
    }
}
