package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Contract;
import com.example.logistics.entities.InvoiceLine;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Handles persistence operations used when preparing and issuing invoices.
 */
@Repository
@RequiredArgsConstructor
public class ArBillingStore {
    private final EntityManager entityManager;

    /**
     * Finds a contract for preview.
     *
     * @param id contract ID
     * @return contract when it exists
     */
    public Optional<Contract> findContract(Long id) {
        return Optional.ofNullable(entityManager.find(Contract.class, id));
    }

    /**
     * Locks a contract for the duration of invoice issuance.
     *
     * @param id contract ID
     * @return locked contract when it exists
     */
    public Optional<Contract> lockContract(Long id) {
        return Optional.ofNullable(entityManager.find(Contract.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    /**
     * Finds the account issuing an invoice.
     *
     * @param email account email
     * @return issuing account
     */
    public UserAccount findActor(String email) {
        return entityManager.createQuery("select u from UserAccount u where u.email = :email", UserAccount.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    /**
     * Reserves a number for an invoice.
     *
     * @return next sequence value
     */
    public Number nextInvoiceNumber() {
        return (Number) entityManager.createNativeQuery("select nextval('app_id_seq')").getSingleResult();
    }

    /**
     * Persists an invoice line referencing the billed order.
     *
     * @param line invoice line with amounts populated
     * @param orderId billed order ID
     */
    public void saveLine(InvoiceLine line, Long orderId) {
        line.setOrder(entityManager.getReference(ShipmentOrder.class, orderId));
        entityManager.persist(line);
    }
}
