/**
 * Web concerns shared by every module: the exceptions that map to Problem Details responses (RFC 9457), and the
 * handler that writes them.
 * <p>
 * A named interface, so other modules may use its public types ({@code NotFoundException}). Without it, Spring
 * Modulith treats a module's sub-packages as internal.
 */
@NamedInterface("web")
package com.pinkkila.api.shared.web;

import org.springframework.modulith.NamedInterface;
