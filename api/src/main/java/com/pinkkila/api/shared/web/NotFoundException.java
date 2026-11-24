package com.pinkkila.api.shared.web;

/**
 * What the request asked for doesn't exist, or the caller isn't allowed to know it does, e.g. an inactive product.
 * {@link GlobalExceptionHandler} answers it with 404 Problem Details.
 * <p>
 * It doesn't know about HTTP, so services can throw it and stay independent of the web layer.
 */
public class NotFoundException extends RuntimeException {

    /**
     * @param message the Problem Details {@code detail}, so it must be safe to show to the client
     */
    public NotFoundException(String message) {
        super(message);
    }

}
