package com.pinkkila.api.wallet;

import com.pinkkila.api.shared.jdbc.JdbcConverters;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * The wallet module's converters for Spring Data JDBC: {@link WalletId} and {@link WalletEntryId} to and from
 * {@code uuid}. The {@code customer_id}'s converters come from {@code customers.CustomersJdbcConverters}.
 */
@Component
class WalletJdbcConverters implements JdbcConverters {

    @Override
    public List<Converter<?, ?>> converters() {
        return List.of(new WalletIdWritingConverter(), new WalletIdReadingConverter(),
                new WalletEntryIdWritingConverter(), new WalletEntryIdReadingConverter());
    }

    @WritingConverter
    static final class WalletIdWritingConverter implements Converter<WalletId, UUID> {

        @Override
        public UUID convert(WalletId source) {
            return source.value();
        }

    }

    @ReadingConverter
    static final class WalletIdReadingConverter implements Converter<UUID, WalletId> {

        @Override
        public WalletId convert(@NonNull UUID source) {
            return new WalletId(source);
        }

    }

    @WritingConverter
    static final class WalletEntryIdWritingConverter implements Converter<WalletEntryId, UUID> {

        @Override
        public UUID convert(WalletEntryId source) {
            return source.value();
        }

    }

    @ReadingConverter
    static final class WalletEntryIdReadingConverter implements Converter<UUID, WalletEntryId> {

        @Override
        public WalletEntryId convert(@NonNull UUID source) {
            return new WalletEntryId(source);
        }

    }

}
