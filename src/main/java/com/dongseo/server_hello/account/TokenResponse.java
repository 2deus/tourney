package com.dongseo.server_hello.account;

public record TokenResponse(String accessToken, String tokenType, long expiresIn) {}
