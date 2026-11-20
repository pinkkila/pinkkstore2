package com.pinkkila.authserver.account;

import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface UserAccountRepository extends CrudRepository<UserAccount, UserId> {

    /**
     * @param normalizedEmail an email normalized with {@link UserAccount#normalizeEmail(String)}
     */
    Optional<UserAccount> findByEmail(String normalizedEmail);

    /**
     * @param normalizedEmail an email normalized with {@link UserAccount#normalizeEmail(String)}
     */
    boolean existsByEmail(String normalizedEmail);

}
