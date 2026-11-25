package com.pinkkila.api;

import com.pinkkila.api.shared.jdbc.JdbcConversionConfig;
import com.pinkkila.api.shared.jdbc.JdbcConverters;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A Spring Data JDBC slice ({@code @DataJdbcTest}) with a Testcontainers PostgreSQL database. Each test runs in a
 * transaction that's rolled back afterwards.
 * <p>
 * The slice starts every repository in the api, not just the tested module's, and Spring Data JDBC has one set of
 * converters for all of them. So it includes every module's {@link JdbcConverters} component. Otherwise a repository
 * whose query uses another module's typed id, such as the wallet's {@code findByCustomerId(CustomerId)}, would fail
 * to start in every other module's repository tests. {@code JdbcConversionConfig} adds {@code UserId}'s converters.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DataJdbcTest(includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JdbcConverters.class))
@Import({TestcontainersConfiguration.class, JdbcConversionConfig.class})
public @interface RepositoryTest {
}
