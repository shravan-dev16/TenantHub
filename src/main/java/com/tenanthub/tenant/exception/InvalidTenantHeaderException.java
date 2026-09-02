package com.tenanthub.tenant.exception;

public class InvalidTenantHeaderException extends RuntimeException {

    public InvalidTenantHeaderException(String message) {
        super(message);
    }
}
