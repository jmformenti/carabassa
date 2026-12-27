package org.atypical.carabassa.security.service;

import org.atypical.carabassa.core.model.Permission;
import org.atypical.carabassa.security.entity.UserEntity;
import org.atypical.carabassa.security.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@ConditionalOnProperty(name = "carabassa.auth.enabled", havingValue = "true")
public class UserDetailsServiceImpl implements UserDetailsService {

    /** The authority of who has logged in. The one who comes with a personal token does not have it. */
    public static final String SESSION = "SESSION";

    @Autowired
    private UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        return new User(
                user.getUsername(),
                user.getPasswordHash(),
                user.isEnabled(),
                true, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()), new SimpleGrantedAuthority(SESSION),
                        new SimpleGrantedAuthority(Permission.WRITE))
        );
    }

}
