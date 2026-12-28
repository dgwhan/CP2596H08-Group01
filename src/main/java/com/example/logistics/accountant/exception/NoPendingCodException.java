package com.example.logistics.accountant.exception;

public class NoPendingCodException extends RuntimeException {
    public NoPendingCodException() { super("There are no pending COD orders through this date."); }
}
