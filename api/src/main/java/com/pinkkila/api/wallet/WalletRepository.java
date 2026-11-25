package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CustomerId;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface WalletRepository extends CrudRepository<Wallet, WalletId> {

    Optional<Wallet> findByCustomerId(CustomerId customerId);

    /**
     * Inserts the wallet unless the customer has one. If another transaction has inserted a wallet for the same
     * customer but not committed yet, Postgres waits for it: after a commit this inserts nothing.
     *
     * @return whether the row was inserted
     */
    @Modifying
    @Query("""
            INSERT INTO wallet (id, customer_id, balance, version)
            VALUES (:id, :customerId, :balance, 0)
            ON CONFLICT (customer_id) DO NOTHING
            """)
    boolean insertIfAbsent(@Param("id") WalletId id, @Param("customerId") CustomerId customerId,
                           @Param("balance") long balance);

}
