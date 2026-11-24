/**
 * Security for the whole api: the resource server configuration, the Problem Details for 401 and 403, and
 * {@link com.pinkkila.api.shared.security.CurrentUser @CurrentUser}.
 * <p>
 * A named interface, so other modules may use its public types ({@code @CurrentUser}, {@code UserId}). Without it,
 * Spring Modulith treats a module's sub-packages as internal.
 */
@NamedInterface("security")
package com.pinkkila.api.shared.security;

import org.springframework.modulith.NamedInterface;
