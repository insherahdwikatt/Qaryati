package com.qaryati.user;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

/** Persistence model only: never returned by a controller or logged. */
@Entity
@Table(name = "users")
public class UserAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String username;
    @Column(name = "password_hash")
    private String passwordHash;
    private Boolean enabled;
    @ManyToMany
    @JoinTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected UserAccount() {}
    public UserAccount(String username, String passwordHash, boolean enabled, Set<Role> roles) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.roles.addAll(roles);
    }
    public String getUsername() { return username; }
    public Long getId() { return id; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isEnabled() { return Boolean.TRUE.equals(enabled); }
    public Set<Role> getRoles() { return Set.copyOf(roles); }
}
