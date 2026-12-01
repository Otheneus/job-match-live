package com.jobmatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JobMatchApplication {
    public static void main(String[] args) {
        SpringApplication.run(JobMatchApplication.class, args);
    }
}
