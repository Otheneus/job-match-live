package com.jobmatch.config;

import com.jobmatch.common.ErrorReporter;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.LazyInitializationExcludeFilter;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;

/**
 * Beans are lazy by default (spring.main.lazy-initialization) to start faster on a 0.1-CPU host,
 * but these must still start eagerly: Flyway migrations and Hibernate schema validation, so a bad
 * schema fails the deploy instead of the first user request, and the error reporter (Sentry init).
 */
@Configuration
class StartupConfig {

    @Bean
    static LazyInitializationExcludeFilter eagerStartupBeans() {
        return LazyInitializationExcludeFilter.forBeanTypes(FlywayMigrationInitializer.class,
                EntityManagerFactory.class, LocalContainerEntityManagerFactoryBean.class, ErrorReporter.class);
    }
}
