package com.pinkkila.api.shared.security;

import com.pinkkila.api.shared.jdbc.JdbcConverters;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data JDBC converters for {@link UserId}: to and from {@code uuid}, e.g. a customer's {@code subject}.
 * <p>
 * Not a {@code @Component}: {@code JdbcConversionConfig} imports it, so every repository test that imports
 * {@code JdbcConversionConfig} gets it too. Public for that import.
 */
public final class UserIdJdbcConverters implements JdbcConverters {

    @Override
    public List<Converter<?, ?>> converters() {
        return List.of(new UserIdWritingConverter(), new UserIdReadingConverter());
    }

    @WritingConverter
    static final class UserIdWritingConverter implements Converter<UserId, UUID> {

        @Override
        public UUID convert(UserId source) {
            return source.value();
        }

    }

    @ReadingConverter
    static final class UserIdReadingConverter implements Converter<UUID, UserId> {

        @Override
        public UserId convert(@NonNull UUID source) {
            return new UserId(source);
        }

    }

}
