package com.pinkkila.api.customers;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@link CustomerId} controller parameter that is filled with the signed-in customer's id:
 * {@code wallet(@CurrentCustomer CustomerId customerId)}. The customer is created first if it doesn't exist yet, so
 * any endpoint that declares the parameter provisions the customer (ADR 0010).
 * <p>
 * It gives only the id. Other modules don't need the profile, and the email stays in the customers module.
 *
 * @see CurrentCustomerArgumentResolver
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentCustomer {
}
