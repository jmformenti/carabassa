package org.atypical.carabassa.security.controller;

import jakarta.validation.Valid;
import org.atypical.carabassa.security.dto.LoginRequest;
import org.atypical.carabassa.security.dto.LoginResponse;
import org.atypical.carabassa.security.dto.UserRequest;
import org.atypical.carabassa.security.dto.UserResponse;
import org.atypical.carabassa.security.service.AccountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(name = "carabassa.auth.enabled", havingValue = "true")
public class AuthController {

    @Autowired
    private AccountService accountService;

    // -------------------------------------------------------------------------
    // Session (the login is public)
    // -------------------------------------------------------------------------

    @PostMapping("/login")
    public LoginResponse login(@RequestBody @Valid LoginRequest request) {
        return orUnauthorized(() -> accountService.login(request));
    }

    @PostMapping("/refresh")
    public LoginResponse refreshToken(Principal principal) {
        return orUnauthorized(() -> accountService.refresh(principal.getName()));
    }

    // -------------------------------------------------------------------------
    // User management (ADMIN only — enforced by SecurityConfiguration)
    // -------------------------------------------------------------------------

    @GetMapping("/users")
    public List<UserResponse> findAll() {
        return accountService.findAll();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@RequestBody @Valid UserRequest request) {
        return accountService.create(request);
    }

    @PutMapping("/users/{id}")
    public UserResponse update(@PathVariable Long id, @RequestBody @Valid UserRequest request) {
        return accountService.update(id, request);
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        accountService.delete(id);
    }

    // -------------------------------------------------------------------------
    // Self-service (authenticated users)
    // -------------------------------------------------------------------------

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMyPassword(@RequestBody @Valid PasswordChangeRequest request, Principal principal) {
        accountService.changePassword(principal.getName(), request.password());
    }

    @PutMapping("/me/default-dataset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateMyDefaultDataset(@RequestBody DefaultDatasetRequest request, Principal principal) {
        accountService.changeDefaultDataset(principal.getName(), request.defaultDataset());
    }

    private LoginResponse orUnauthorized(Supplier<LoginResponse> session) {
        try {
            return session.get();
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage(), e);
        }
    }

}

record PasswordChangeRequest(String password) {}
record DefaultDatasetRequest(String defaultDataset) {}
