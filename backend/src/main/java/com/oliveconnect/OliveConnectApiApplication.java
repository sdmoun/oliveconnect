package com.oliveconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OliveConnectApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(OliveConnectApiApplication.class, args);
    }
}
