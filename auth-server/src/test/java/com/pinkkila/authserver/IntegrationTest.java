package com.pinkkila.authserver;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A full application context with MockMvc, a Testcontainers PostgreSQL database, the {@code test} profile
 * ({@code application-test.yaml}) and {@link TestAccounts}. Every test class using it shares one cached context, so
 * tests create their own accounts instead of relying on shared data.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAccounts.class})
public @interface IntegrationTest {
}
