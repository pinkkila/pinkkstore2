package com.pinkkila.api.shared.jdbc;

import com.pinkkila.api.shared.security.UserIdJdbcConverters;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.jdbc.repository.config.JdbcConfiguration;

import java.util.List;

/**
 * Registers every module's {@link JdbcConverters} with Spring Data JDBC.
 * <p>
 * It defines only the {@link JdbcCustomConversions} bean, which Spring Boot's own JDBC configuration backs off for,
 * and keeps the rest of Boot's setup. Extending {@code AbstractJdbcConfiguration}, as auth-server does, would replace
 * all of it.
 * <p>
 * Public, because repository tests in other modules' packages import it: {@code @DataJdbcTest} doesn't scan
 * configuration classes. It imports the converters for {@code shared}'s own typed id, {@code UserId}, so those
 * tests get them too.
 */
@Configuration(proxyBeanMethods = false)
@Import(UserIdJdbcConverters.class)
public class JdbcConversionConfig {

    @Bean
    JdbcCustomConversions jdbcCustomConversions(JdbcDialect dialect, ObjectProvider<JdbcConverters> modules) {
        List<Converter<?, ?>> converters = modules.orderedStream()
                .flatMap(module -> module.converters().stream())
                .toList();
        // The same call Spring Data's AbstractJdbcConfiguration makes, so the dialect's own converters are kept
        return JdbcConfiguration.createCustomConversions(dialect, converters);
    }

}
