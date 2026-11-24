package com.pinkkila.api.catalog;

import com.pinkkila.api.shared.jdbc.JdbcConverters;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * The catalog's converters for Spring Data JDBC: {@link ProductId} to and from {@code uuid}.
 */
@Component
class CatalogJdbcConverters implements JdbcConverters {

    @Override
    public List<Converter<?, ?>> converters() {
        return List.of(new ProductIdWritingConverter(), new ProductIdReadingConverter());
    }

    @WritingConverter
    static final class ProductIdWritingConverter implements Converter<ProductId, UUID> {

        @Override
        public UUID convert(ProductId source) {
            return source.value();
        }

    }

    @ReadingConverter
    static final class ProductIdReadingConverter implements Converter<UUID, ProductId> {

        @Override
        public ProductId convert(@NonNull UUID source) {
            return new ProductId(source);
        }

    }

}
