package com.dongseo.server_hello.Exception;

// a rule about the input that annotations alone cannot check (e.g. one field against another) -> 400
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) { super(message); }
}
