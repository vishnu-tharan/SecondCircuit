package com.secondcircuit.service;

import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.UserRepository;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService implements UserDetailsService {

    private static final String INITIAL_ADMIN_ID = "initial-admin";
    private final UserRepository users;
    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private boolean emailIndexReady;

    public UserService(UserRepository users, MongoTemplate mongo,
            PasswordEncoder passwordEncoder, Validator validator) {
        this.users = users;
        this.mongo = mongo;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    public UserDtos.Profile register(UserDtos.Registration input) {
        validatePassword(input.password());
        if (!input.password().equals(input.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The passwords do not match.");
        }
        ensureEmailIndex();
        String email = normalizeEmail(input.email());
        User user = new User(null, input.name().strip(), email, passwordEncoder.encode(input.password()),
                input.phone().strip(), input.district().strip(), input.town().strip(), User.Role.USER);
        try {
            return UserDtos.Profile.from(users.insert(user));
        } catch (DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "An account already uses this email address.");
        }
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        User user = users.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
        return org.springframework.security.core.userdetails.User.withUsername(user.getId())
                .password(user.getPasswordHash()).roles(user.getRole().name())
                .disabled(!user.isActive()).build();
    }

    public Optional<User> findActiveAccount(String id) {
        return users.findById(id).filter(User::isActive);
    }

    public UserDtos.Profile profile(String id) {
        return findActiveAccount(id).map(UserDtos.Profile::from)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in again."));
    }

    public UserDtos.Profile updateProfile(String id, UserDtos.ProfileUpdate input) {
        Query query = Query.query(Criteria.where("id").is(id).and("active").is(true));
        Update update = new Update().set("name", input.name().strip()).set("phone", input.phone().strip())
                .set("district", input.district().strip()).set("town", input.town().strip())
                .set("updatedAt", Instant.now());
        User user = mongo.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), User.class);
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in again.");
        }
        return UserDtos.Profile.from(user);
    }

    public void initializeAdmin(String email, String password) {
        if (users.existsByRole(User.Role.ADMIN)) {
            return;
        }
        String address = normalizeEmail(email);
        if (!validator.validateValue(UserDtos.Registration.class, "email", address).isEmpty()) {
            throw new IllegalStateException("ADMIN_EMAIL must be a valid email address.");
        }
        validatePassword(password);
        ensureEmailIndex();
        try {
            users.insert(new User(INITIAL_ADMIN_ID, "Administrator", address, passwordEncoder.encode(password),
                    "", "", "", User.Role.ADMIN));
        } catch (DuplicateKeyException exception) {
            if (!users.existsByRole(User.Role.ADMIN)) {
                throw new IllegalStateException("ADMIN_EMAIL is already used by an existing account.");
            }
        }
    }

    private synchronized void ensureEmailIndex() {
        if (!emailIndexReady) {
            mongo.indexOps(User.class).createIndex(new Index().on("email", Sort.Direction.ASC).unique());
            emailIndexReady = true;
        }
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void validatePassword(String password) {
        if (password.isBlank() || password.length() < 10 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use at least 10 characters and at most 72 UTF-8 bytes for the password.");
        }
    }
}
