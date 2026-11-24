/**
 * Spring Data JDBC setup for the whole api. Each module contributes the converters for its own typed ids by
 * implementing {@link com.pinkkila.api.shared.jdbc.JdbcConverters JdbcConverters}.
 * <p>
 * A named interface, so other modules may use its public types. Without it, Spring Modulith treats a module's
 * sub-packages as internal.
 */
@NamedInterface("jdbc")
package com.pinkkila.api.shared.jdbc;

import org.springframework.modulith.NamedInterface;
