package org.atypical.carabassa.security.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

@Getter
@AllArgsConstructor
public class PersonalTokenResponse {

    private Long id;
    private String name;
    private Instant createdAt;
    private boolean writable;
    private Instant expiresAt;  // null if it never expires

}
