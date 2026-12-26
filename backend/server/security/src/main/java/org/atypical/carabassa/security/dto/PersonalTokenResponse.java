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

}
