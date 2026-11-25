package com.pinkkila.api.customers;

import com.pinkkila.api.shared.security.UserId;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface CustomerRepository extends CrudRepository<Customer, CustomerId> {

    Optional<Customer> findBySubject(UserId subject);

    /**
     * Inserts the customer unless one with this subject exists. If another transaction has inserted the same subject
     * but not committed yet, Postgres waits for it: after a commit this inserts nothing, after a rollback it inserts.
     *
     * @return whether the row was inserted
     */
    @Modifying
    @Query("""
            INSERT INTO customer (id, subject, email, version)
            VALUES (:id, :subject, :email, 0)
            ON CONFLICT (subject) DO NOTHING
            """)
    boolean insertIfAbsent(@Param("id") CustomerId id, @Param("subject") UserId subject, @Param("email") String email);

    /**
     * Changes the email only if it's different. Two parallel requests with the same new email can't conflict: the
     * second one waits for the first, then finds the email already changed and updates nothing.
     *
     * @return whether the email changed
     */
    @Modifying
    @Query("""
            UPDATE customer
            SET email = :email, version = version + 1
            WHERE subject = :subject AND email <> :email
            """)
    boolean updateEmail(@Param("subject") UserId subject, @Param("email") String email);

}
