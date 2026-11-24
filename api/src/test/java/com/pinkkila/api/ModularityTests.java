package com.pinkkila.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Spring Modulith treats each direct sub-package of {@code com.pinkkila.api} as a module (ADR 0006).
 */
@DisplayName("Module structure")
class ModularityTests {

    private static final ApplicationModules MODULES = ApplicationModules.of(ApiApplication.class);

    @Test
    @DisplayName("Should keep module internals private and have no cycles between modules")
    void verifiesModularStructure() {
        MODULES.verify();
    }

    @Test
    @DisplayName("Should write the module diagrams and canvases to build/spring-modulith-docs")
    void writesDocumentation() {
        new Documenter(MODULES).writeDocumentation();
    }

}
