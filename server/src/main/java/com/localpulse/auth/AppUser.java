package com.localpulse.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    private UUID id;
    private String phoneHash;
    private String handle;
    /** Set by the community module, which checks it. */
    @Column(insertable = false, updatable = false)
    private String nickname;
    @Enumerated(EnumType.STRING)
    private Role role;
    private Instant createdAt;

    protected AppUser() {
    }

    public AppUser(String phoneHash, Role role, Instant now) {
        this.id = UUID.randomUUID();
        this.phoneHash = phoneHash;
        this.handle = "commuter-" + id.toString().substring(0, 8);
        this.role = role;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getHandle() {
        return handle;
    }

    /** The name this person chose to show others, or null. */
    public String getNickname() {
        return nickname;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
