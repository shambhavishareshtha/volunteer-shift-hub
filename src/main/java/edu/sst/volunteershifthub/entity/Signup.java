package edu.sst.volunteershifthub.entity;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "signups")
public class Signup {
    public enum Status { CONFIRMED, CANCELLED }
    public enum CancellationReason { VOLUNTEER, SHIFT_CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "volunteer_id", nullable = false, updatable = false)
    private Account volunteer;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_id", nullable = false, updatable = false)
    private VolunteerShift shift;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.CONFIRMED;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    private Instant cancelledAt;
    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private CancellationReason cancellationReason;

    protected Signup() {}

    public Signup(Account volunteer, VolunteerShift shift, Instant now) {
        this.volunteer = volunteer;
        this.shift = shift;
        this.createdAt = now;
    }

    public void cancel(CancellationReason reason, Instant now) {
        status = Status.CANCELLED;
        cancelledAt = now;
        cancellationReason = reason;
    }

    public Long getId() { return id; }
    public Account getVolunteer() { return volunteer; }
    public VolunteerShift getShift() { return shift; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public CancellationReason getCancellationReason() { return cancellationReason; }
}
