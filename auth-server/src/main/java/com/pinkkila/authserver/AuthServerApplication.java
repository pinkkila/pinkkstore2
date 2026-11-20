package com.pinkkila.authserver;

import com.pinkkila.authserver.config.RequiredPropertiesInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthServerApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(AuthServerApplication.class);
        application.addInitializers(new RequiredPropertiesInitializer());
        application.run(args);
    }

}
