package edu.sst.volunteershifthub.entity;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account extends TimedEntity {
    public enum Role { ORGANIZER, VOLUNTEER }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String displayName;
    @Column(nullable = false, length = 254, updatable = false)
    private String email;
    @Column(nullable = false, length = 100)
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private Role role;

    protected Account() {}

    public Account(String displayName, String email, String passwordHash, Role role, Instant now) {
        this.displayName = displayName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        created(now);
    }

    public Long getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
}
