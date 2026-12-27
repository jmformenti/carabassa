package org.atypical.carabassa.security.service;

import org.apache.commons.codec.digest.DigestUtils;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.security.dto.NewPersonalTokenResponse;
import org.atypical.carabassa.security.dto.PersonalTokenResponse;
import org.atypical.carabassa.security.dto.TokenExpiration;
import org.atypical.carabassa.security.entity.PersonalTokenEntity;
import org.atypical.carabassa.security.entity.UserEntity;
import org.atypical.carabassa.security.repository.PersonalTokenRepository;
import org.atypical.carabassa.security.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/** The tokens with which the users let an agent or a script use the API without their password. */
@Service
@ConditionalOnProperty(name = "carabassa.auth.enabled", havingValue = "true")
public class PersonalTokenService {

    /** How every personal token starts. The one of a session never does. */
    public static final String PREFIX = "cbs_";

    private static final int RANDOM_BYTES = 32;

    private final StringKeyGenerator keyGenerator =
            new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), RANDOM_BYTES);

    @Autowired
    private PersonalTokenRepository personalTokenRepository;

    @Autowired
    private UserRepository userRepository;

    public List<PersonalTokenResponse> findAll(String username) {
        return personalTokenRepository.findByUserUsernameOrderByIdDesc(username).stream()
                .map(token -> new PersonalTokenResponse(token.getId(), token.getName(), token.getCreatedAt(),
                        token.isWritable(), token.getExpiresAt()))
                .toList();
    }

    /** The answer is the only place where the token can be seen. */
    @Transactional(rollbackFor = Exception.class)
    public NewPersonalTokenResponse create(String username, String name, boolean writable, TokenExpiration expiration) {
        if (personalTokenRepository.existsByUserUsernameAndName(username, name)) {
            throw new EntityExistsException("You already have a token with this name");
        }
        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
        String token = PREFIX + keyGenerator.generateKey();
        PersonalTokenEntity saved = personalTokenRepository.save(
                new PersonalTokenEntity(user, name, hash(token), writable, expiration.from(Instant.now())));
        return new NewPersonalTokenResponse(saved.getId(), saved.getName(), saved.getCreatedAt(),
                saved.isWritable(), saved.getExpiresAt(), token);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(String username, Long id) {
        PersonalTokenEntity token = personalTokenRepository.findByIdAndUserUsername(id, username)
                .orElseThrow(() -> new EntityNotFoundException("Token id=" + id + " not found"));
        personalTokenRepository.delete(token);
    }

    /** The token, if it can be used: it exists, it has not expired and the account of its user is enabled. */
    public Optional<PersonalTokenEntity> findUsable(String token) {
        return personalTokenRepository.findByTokenHash(hash(token))
                .filter(found -> !found.isExpired() && found.getUser().isEnabled());
    }

    // a slow hash, as the one of the passwords, adds nothing to a long random text
    private String hash(String token) {
        return DigestUtils.sha256Hex(token);
    }

}
