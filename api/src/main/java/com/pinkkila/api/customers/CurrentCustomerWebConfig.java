package com.pinkkila.api.customers;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Registers {@link CurrentCustomerArgumentResolver}. As a {@link WebMvcConfigurer}, it's part of every
 * {@code @WebMvcTest}, including other modules' tests, which have no {@link CustomerService}. So the service is
 * looked up only when a parameter is resolved.
 */
@Configuration(proxyBeanMethods = false)
class CurrentCustomerWebConfig implements WebMvcConfigurer {

    private final ObjectProvider<CustomerService> customerService;

    CurrentCustomerWebConfig(ObjectProvider<CustomerService> customerService) {
        this.customerService = customerService;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentCustomerArgumentResolver(customerService));
    }

}
