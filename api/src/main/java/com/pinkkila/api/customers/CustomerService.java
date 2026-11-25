package com.pinkkila.api.customers;

import com.pinkkila.api.shared.security.UserId;
import com.pinkkila.api.shared.web.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customers module's API. Customers are created just in time, the first time a user's token reaches the api
 * (ADR 0010). Controllers get the customer's id with {@link CurrentCustomer @CurrentCustomer}, which calls
 * {@link #getOrCreate(UserId, String)}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customers;

    private final ApplicationEventPublisher events;

    /**
     * Returns the id of the user's customer, and creates the customer if it doesn't exist yet. The first call
     * publishes {@link CustomerRegistered}. It also updates the stored email when the token's email is different.
     * <p>
     * An existing customer only costs a lookup by subject. Parallel first calls for the same user create one
     * customer and publish one event, because only one {@code INSERT ... ON CONFLICT DO NOTHING} can insert.
     *
     * @param subject the access token's {@code sub}
     * @param email   the access token's {@code email} claim
     */
    @Transactional
    public CustomerId getOrCreate(UserId subject, String email) {
        Customer customer = customers.findBySubject(subject).orElseGet(() -> create(subject, email));
        if (!customer.getEmail().equals(email) && customers.updateEmail(subject, email)) {
            log.info("Customer email updated: customerId={}", customer.getId());
        }
        return customer.getId();
    }

    private Customer create(UserId subject, String email) {
        CustomerId id = CustomerId.generate();
        if (customers.insertIfAbsent(id, subject, email)) {
            events.publishEvent(new CustomerRegistered(id));
            log.info("Customer provisioned: customerId={}", id);
        }
        // This transaction's row, or the one a parallel request inserted first. The insert waited for that request
        // to commit, and each statement sees all commits before it (Postgres's default READ COMMITTED isolation).
        return customers.findBySubject(subject).orElseThrow();
    }

    /**
     * Package-private: only {@code GET /store/me} returns the email.
     */
    @Transactional(readOnly = true)
    CustomerResponse findCustomer(CustomerId id) {
        return customers.findById(id)
                .map(customer -> new CustomerResponse(customer.getId(), customer.getEmail()))
                .orElseThrow(() -> new NotFoundException("Customer " + id + " was not found."));
    }

}
