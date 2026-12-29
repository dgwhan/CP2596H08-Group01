package com.example.logistics.accountant.service;

/** A payroll domain error with a stable code and optional form field. */
public class PayrollException extends IllegalArgumentException {
    private final String code;
    private final String field;

    public PayrollException(String code, String message) {
        this(code, null, message);
    }

    public PayrollException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public String code() { return code; }
    public String field() { return field; }
}
