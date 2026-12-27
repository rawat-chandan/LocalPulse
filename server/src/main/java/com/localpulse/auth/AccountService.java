package com.localpulse.auth;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {

    private final UserRepository users;
    private final PhoneHasher hasher;
    private final AuthProperties properties;
    private final JdbcClient jdbc;
    private final Clock clock;

    public AccountService(UserRepository users, PhoneHasher hasher, AuthProperties properties, JdbcClient jdbc,
            Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.properties = properties;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** One phone is one account. The role follows the moderator list at every sign-in. */
    @Transactional
    public AppUser signIn(String phone) {
        String hash = hasher.hash(phone);
        Role role = properties.moderatorPhones() != null && properties.moderatorPhones().contains(phone)
                ? Role.MODERATOR : Role.COMMUTER;
        AppUser fresh = new AppUser(hash, role, clock.instant());
        jdbc.sql("""
                insert into app_user (id, phone_hash, handle, role, created_at)
                values (?, ?, ?, ?, ?) on conflict (phone_hash) do nothing
                """)
                .params(fresh.getId(), hash, fresh.getHandle(), role.name(),
                        Timestamp.from(fresh.getCreatedAt()))
                .update();
        AppUser user = users.findByPhoneHash(hash).orElseThrow();
        user.setRole(role);
        return user;
    }

    @Transactional(readOnly = true)
    public AppUser get(UUID id) {
        return users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }
}
