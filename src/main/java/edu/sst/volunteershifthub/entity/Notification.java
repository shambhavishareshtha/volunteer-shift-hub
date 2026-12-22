package edu.sst.volunteershifthub.entity;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "notifications")
public class Notification {
    public enum Type { SHIFT_CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false, updatable = false)
    private Account recipient;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "signup_id", nullable = false, updatable = false)
    private Signup signup;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private Type type = Type.SHIFT_CANCELLED;
    @Column(nullable = false, length = 300, updatable = false)
    private String message;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    private Instant readAt;

    protected Notification() {}

    public Notification(Signup signup, Instant now) {
        this.recipient = signup.getVolunteer();
        this.signup = signup;
        this.message = "Your shift was cancelled: " + signup.getShift().getTitle();
        this.createdAt = now;
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public Long getId() { return id; }
    public Signup getSignup() { return signup; }
    public Type getType() { return type; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
