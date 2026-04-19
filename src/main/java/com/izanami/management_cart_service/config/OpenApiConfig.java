package com.izanami.management_cart_service.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Publishes the {@link OpenAPI} bean consumed by springdoc to render the
 * Swagger UI and the OpenAPI JSON. Sets the API title, description, version,
 * contact and license metadata shown at the top of {@code /swagger-ui.html}.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cartServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Management Cart Service API")
                        .description("REST API for managing shopping carts and computing financial values.")
                        .version("v1")
                        .contact(new Contact().name("Izanami Studio"))
                        .license(new License().name("Proprietary")));
    }
}
