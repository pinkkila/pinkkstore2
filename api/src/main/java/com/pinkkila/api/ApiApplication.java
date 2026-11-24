package com.pinkkila.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

// No @EnableAsync: @ApplicationModuleListener runs asynchronously, and Spring Modulith enables async processing
// itself when the application doesn't (EventPublicationAutoConfiguration).
@SpringBootApplication
@ConfigurationPropertiesScan
public class ApiApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(ApiApplication.class);
        application.addInitializers(new RequiredPropertiesInitializer());
        application.run(args);
    }

}
