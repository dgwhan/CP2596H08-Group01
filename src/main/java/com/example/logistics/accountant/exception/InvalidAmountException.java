package com.example.logistics.accountant.exception;

public class InvalidAmountException extends RuntimeException {
    public InvalidAmountException() { super("Received amount must be between zero and the expected total."); }
}
