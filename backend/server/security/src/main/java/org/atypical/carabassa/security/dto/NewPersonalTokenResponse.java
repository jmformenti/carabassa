package org.atypical.carabassa.security.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

/** The only answer with the token. It is not a record because Spring can write it in the log, and a record shows its fields. */
@Getter
@AllArgsConstructor
public class NewPersonalTokenResponse {

    private Long id;
    private String name;
    private Instant createdAt;
    private boolean writable;
    private Instant expiresAt;  // null if it never expires
    private String token;

}
