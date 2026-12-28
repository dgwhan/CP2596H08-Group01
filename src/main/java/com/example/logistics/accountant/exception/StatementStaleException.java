package com.example.logistics.accountant.exception;

public class StatementStaleException extends StatementDraftException {
    public StatementStaleException() {
        super("Statement source data has changed. Recalculate the draft before closing it.");
    }
}
