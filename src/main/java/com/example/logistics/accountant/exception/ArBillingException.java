package com.example.logistics.accountant.exception;

/**
 * Indicates that a billing request cannot be completed for the current data.
 */
public class ArBillingException extends IllegalStateException {
    /**
     * Creates a billing exception with a user-facing explanation.
     *
     * @param message explanation of the billing failure
     */
    public ArBillingException(String message) {
        super(message);
    }
}
