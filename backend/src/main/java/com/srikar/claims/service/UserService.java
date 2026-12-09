package com.srikar.claims.service;

import com.srikar.claims.domain.Role;
import com.srikar.claims.domain.User;
import com.srikar.claims.exception.DuplicateUsernameException;
import com.srikar.claims.exception.ResourceNotFoundException;
import com.srikar.claims.repository.UserRepository;
import com.srikar.claims.web.dto.RegisterRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Public self-registration always creates a CUSTOMER. */
    @Transactional
    public User registerCustomer(RegisterRequest request) {
        return create(request, Role.CUSTOMER);
    }

    @Transactional
    public User create(RegisterRequest request, Role role) {
        String username = request.username().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException(username);
        }
        User user = new User(username, passwordEncoder.encode(request.password()),
                request.fullName().trim(), request.email().trim().toLowerCase(), role);
        User saved = userRepository.save(user);
        log.info("event=USER_CREATED user={} role={}", saved.getUsername(), role);
        return saved;
    }

    @Transactional(readOnly = true)
    public User getByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> ResourceNotFoundException.user(username));
    }

    @Transactional(readOnly = true)
    public User getById(Long id) {
        return userRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.user(id));
    }

    @Transactional(readOnly = true)
    public List<User> listAll() {
        return userRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<User> listByRole(Role role) {
        return userRepository.findByRoleOrderByUsernameAsc(role);
    }
}
