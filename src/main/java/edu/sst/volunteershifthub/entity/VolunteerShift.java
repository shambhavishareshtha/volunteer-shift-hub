package edu.sst.volunteershifthub.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.*;

@Entity
@Table(name = "volunteer_shifts")
public class VolunteerShift extends TimedEntity {
    public enum Status { OPEN, CANCELLED, COMPLETED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    private OrganizerProfile owner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private Event event;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false, length = 2000)
    private String description;
    @Column(nullable = false)
    private Instant startsAt;
    @Column(nullable = false)
    private Instant endsAt;
    @Column(nullable = false)
    private int capacity;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.OPEN;
    @ElementCollection
    @CollectionTable(name = "shift_tags", joinColumns = @JoinColumn(name = "shift_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private Set<String> causeTags = new HashSet<>();

    protected VolunteerShift() {}

    public VolunteerShift(OrganizerProfile owner, Event event, String title, String description,
                          Set<String> tags, Instant startsAt, Instant endsAt, int capacity, Instant now) {
        this.owner = owner;
        this.event = event;
        created(now);
        replace(title, description, tags, startsAt, endsAt, capacity, now);
    }

    public void replace(String title, String description, Set<String> tags, Instant startsAt,
                        Instant endsAt, int capacity, Instant now) {
        this.title = title;
        this.description = description;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.capacity = capacity;
        causeTags.clear();
        causeTags.addAll(tags);
        updated(now);
    }

    public void cancel(Instant now) {
        status = Status.CANCELLED;
        updated(now);
    }

    public void complete(Instant now) {
        status = Status.COMPLETED;
        updated(now);
    }

    public Long getId() { return id; }
    public OrganizerProfile getOwner() { return owner; }
    public Event getEvent() { return event; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Set<String> getCauseTags() { return causeTags; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public int getCapacity() { return capacity; }
    public Status getStatus() { return status; }
}
