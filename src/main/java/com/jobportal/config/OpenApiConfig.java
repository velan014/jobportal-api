package com.jobportal.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI / Swagger metadata for the REST API documentation.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI jobPortalOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Job Portal API")
                        .version("v1")
                        .description("REST API for the Job Portal application"));
    }
}
