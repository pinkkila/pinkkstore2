package com.pinkkila.authserver;

import org.springframework.boot.SpringApplication;

public class TestAuthServerApplication {
    
    static void main(String[] args) {
        SpringApplication.from(AuthServerApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
    
}
