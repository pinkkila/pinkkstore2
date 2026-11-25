package com.pinkkila.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

// No @EnableAsync: @ApplicationModuleListener runs asynchronously, and Spring Modulith enables async processing
// itself when the application doesn't (EventPublicationAutoConfiguration).
@SpringBootApplication
@ConfigurationPropertiesScan
// @ApplicationModuleTest starts only the tested module's beans, even in DIRECT_DEPENDENCIES mode. A shared module is
// always included, so module tests get the security setup and the typed id converters.
@Modulithic(sharedModules = "shared")
public class ApiApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(ApiApplication.class);
        application.addInitializers(new RequiredPropertiesInitializer());
        application.run(args);
    }

}
