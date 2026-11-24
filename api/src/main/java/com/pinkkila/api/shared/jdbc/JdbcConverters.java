package com.pinkkila.api.shared.jdbc;

import org.springframework.core.convert.converter.Converter;

import java.util.List;

/**
 * The Spring Data JDBC converters a module contributes, usually for its typed ids, e.g. {@code ProductId} to and
 * from {@code uuid}. Each module implements it as a bean next to its id types, and {@link JdbcConversionConfig}
 * collects them all.
 * <p>
 * The modules hand their converters to {@code shared}, not the other way round. A config class in {@code shared}
 * that imported every module's converters would depend on the modules, which already depend on {@code shared}. That
 * cycle would fail {@code ApplicationModules.verify()}.
 */
public interface JdbcConverters {

    /**
     * @return converters annotated with {@code @ReadingConverter} (database to Java) or {@code @WritingConverter}
     * (Java to database)
     */
    List<Converter<?, ?>> converters();

}
