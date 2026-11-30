package com.tenanthub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.flywaydb.core.Flyway;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TenantHubApplication {

    public static void main(String[] args) {
        if ("true".equalsIgnoreCase(System.getenv("TENANTHUB_MIGRATION_ONLY"))) {
            Flyway.configure().dataSource(
                    System.getenv("TENANTHUB_DB_URL"),
                    System.getenv("TENANTHUB_MIGRATION_USERNAME"),
                    System.getenv("TENANTHUB_MIGRATION_PASSWORD")
            ).load().migrate();
            return;
        }
        SpringApplication.run(TenantHubApplication.class, args);
    }
}
