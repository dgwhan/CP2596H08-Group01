package com.example.logistics.common.exception;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ có mã và HTTP status để tầng web ánh xạ thành response API. */
public class ApiException extends RuntimeException {
    private final String code;
    private final HttpStatus status;

    public ApiException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() { return code; }
    public HttpStatus getStatus() { return status; }
}
