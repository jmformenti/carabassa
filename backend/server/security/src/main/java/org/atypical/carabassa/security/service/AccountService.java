package org.atypical.carabassa.security.service;

import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.atypical.carabassa.security.dto.LoginRequest;
import org.atypical.carabassa.security.dto.LoginResponse;
import org.atypical.carabassa.security.dto.UserRequest;
import org.atypical.carabassa.security.dto.UserResponse;
import org.atypical.carabassa.security.entity.UserEntity;
import org.atypical.carabassa.security.repository.PersonalTokenRepository;
import org.atypical.carabassa.security.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import java.util.List;

/** The accounts of the users of the application, and the rules to log in and to manage them. */
@Service
@ConditionalOnProperty(name = "carabassa.auth.enabled", havingValue = "true")
public class AccountService {

    private static final String ROLE_ADMIN = "ADMIN";
    private static final String FIRST_ADMIN_USERNAME = "admin";
    private static final int MAX_FAILED_LOGINS = 3;
    private static final String WRONG_LOGIN_MESSAGE = "Invalid username or password";

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PersonalTokenRepository personalTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /** Not transactional: the exception of a wrong login would undo the count of the wrong ones. */
    public LoginResponse login(LoginRequest request) {
        UserEntity user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new BadCredentialsException(WRONG_LOGIN_MESSAGE));
        checkEnabled(user);

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        } catch (AuthenticationException e) {
            user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
            if (user.getFailedLoginAttempts() >= MAX_FAILED_LOGINS) {
                user.setEnabled(false);
            }
            userRepository.save(user);
            throw new BadCredentialsException(WRONG_LOGIN_MESSAGE, e);
        }

        if (user.getFailedLoginAttempts() > 0) {
            user.setFailedLoginAttempts(0);
            userRepository.save(user);
        }
        return createSession(user);
    }

    public LoginResponse refresh(String username) {
        UserEntity user = findByUsername(username);
        checkEnabled(user);
        return createSession(user);
    }

    public List<UserResponse> findAll() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public UserResponse create(UserRequest request) {
        checkNotRepeated(request.getUsername());
        UserEntity user = new UserEntity(
                request.getUsername(),
                encode(request.getPassword()),
                request.getRole().toUpperCase());
        user.setEnabled(request.isEnabled());
        user.setDefaultDataset(blankToNull(request.getDefaultDataset()));
        return toResponse(userRepository.save(user));
    }

    /** The password and the default dataset only change when they are given. */
    @Transactional(rollbackFor = Exception.class)
    public UserResponse update(Long id, UserRequest request) {
        UserEntity user = findById(id);
        // somebody must always be able to manage the users
        boolean staysActiveAdmin = request.isEnabled() && ROLE_ADMIN.equals(request.getRole().toUpperCase());
        if (isLastActiveAdmin(user) && !staysActiveAdmin) {
            throw new OperationNotAllowedException("Cannot remove the last ADMIN user");
        }
        if (!user.getUsername().equals(request.getUsername())) {
            checkNotRepeated(request.getUsername());
        }

        user.setUsername(request.getUsername());
        user.setRole(request.getRole().toUpperCase());
        user.setEnabled(request.isEnabled());
        if (request.getDefaultDataset() != null) {
            user.setDefaultDataset(blankToNull(request.getDefaultDataset()));
        }
        if (StringUtils.hasText(request.getPassword())) {
            user.setPasswordHash(encode(request.getPassword()));
        }
        return toResponse(userRepository.save(user));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        UserEntity user = findById(id);
        if (FIRST_ADMIN_USERNAME.equals(user.getUsername())) {
            throw new OperationNotAllowedException("Cannot delete the bootstrap admin user");
        }
        if (isLastActiveAdmin(user)) {
            throw new OperationNotAllowedException("Cannot delete the last ADMIN user");
        }
        personalTokenRepository.deleteByUser(user);
        userRepository.delete(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void changePassword(String username, String password) {
        UserEntity user = findByUsername(username);
        user.setPasswordHash(encode(password));
        userRepository.save(user);
    }

    /** A blank dataset leaves the user without a default one. */
    @Transactional(rollbackFor = Exception.class)
    public void changeDefaultDataset(String username, String defaultDataset) {
        UserEntity user = findByUsername(username);
        user.setDefaultDataset(blankToNull(defaultDataset));
        userRepository.save(user);
    }

    private UserEntity findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User id=" + id + " not found"));
    }

    private UserEntity findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    private void checkNotRepeated(String username) {
        if (userRepository.findByUsername(username).isPresent()) {
            throw new EntityExistsException("Username already exists: " + username);
        }
    }

    private void checkEnabled(UserEntity user) {
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled. Please contact an administrator.");
        }
    }

    private boolean isLastActiveAdmin(UserEntity user) {
        return ROLE_ADMIN.equals(user.getRole()) && user.isEnabled()
                && userRepository.countByRoleAndEnabledTrue(ROLE_ADMIN) <= 1;
    }

    private String encode(String password) {
        Assert.hasText(password, "Password is required");
        return passwordEncoder.encode(password);
    }

    private String blankToNull(String text) {
        return StringUtils.hasText(text) ? text : null;
    }

    private LoginResponse createSession(UserEntity user) {
        String token = jwtService.generateToken(user.getUsername(), user.getRole());
        return new LoginResponse(token, user.getUsername(), user.getRole(), user.getDefaultDataset());
    }

    private UserResponse toResponse(UserEntity user) {
        return new UserResponse(user.getId(), user.getUsername(),
                user.getRole(), user.getDefaultDataset(), user.isEnabled(), user.getCreatedAt());
    }

}
