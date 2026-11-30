package com.group6.web;

import config.DatabaseInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CinemaWebApplication {
    public static void main(String[] args) {
        DatabaseInitializer.initialize();
        SpringApplication.run(CinemaWebApplication.class, args);
    }
}
