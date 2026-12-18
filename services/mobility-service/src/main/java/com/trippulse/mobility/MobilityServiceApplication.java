package com.trippulse.mobility;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class MobilityServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MobilityServiceApplication.class, args);
    }
}
