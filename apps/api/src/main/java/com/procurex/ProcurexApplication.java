package com.procurex;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ProcurexApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProcurexApplication.class, args);
    }
}
