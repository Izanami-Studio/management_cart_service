package com.izanami.management_cart_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Application entry point.
 *
 * <p>Boots Spring, which scans {@code com.izanami.management_cart_service} and wires
 * the controller / service / repository layers, the OpenAPI bean, the request logging
 * filter, and the JPA / H2 auto-configuration.
 */
@SpringBootApplication
public class ManagementCartServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(ManagementCartServiceApplication.class, args);
	}

}
