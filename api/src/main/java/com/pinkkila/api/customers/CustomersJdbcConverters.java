package com.pinkkila.api.customers;

import com.pinkkila.api.shared.jdbc.JdbcConverters;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * The customers module's converters for Spring Data JDBC: {@link CustomerId} to and from {@code uuid}. The
 * {@code subject}'s {@code UserId} converters come from {@code shared}.
 * <p>
 * Other modules store {@code CustomerId}s too, e.g. the wallet's {@code customer_id}. Their module tests include this
 * module for these converters ({@code @ApplicationModuleTest(extraIncludes = "customers")}).
 */
@Component
class CustomersJdbcConverters implements JdbcConverters {

    @Override
    public List<Converter<?, ?>> converters() {
        return List.of(new CustomerIdWritingConverter(), new CustomerIdReadingConverter());
    }

    @WritingConverter
    static final class CustomerIdWritingConverter implements Converter<CustomerId, UUID> {

        @Override
        public UUID convert(CustomerId source) {
            return source.value();
        }

    }

    @ReadingConverter
    static final class CustomerIdReadingConverter implements Converter<UUID, CustomerId> {

        @Override
        public CustomerId convert(@NonNull UUID source) {
            return new CustomerId(source);
        }

    }

}
