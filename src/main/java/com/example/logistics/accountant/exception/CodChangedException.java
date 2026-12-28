package com.example.logistics.accountant.exception;

public class CodChangedException extends RuntimeException {
    public CodChangedException() { super("Pending COD changed. Reload the page and try again."); }
}
