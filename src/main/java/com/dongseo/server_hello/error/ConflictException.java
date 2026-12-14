package com.dongseo.server_hello.error;

public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}