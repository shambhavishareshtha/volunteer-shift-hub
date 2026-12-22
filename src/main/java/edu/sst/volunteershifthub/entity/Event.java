package edu.sst.volunteershifthub.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.*;

@Entity
@Table(name = "events")
public class Event extends TimedEntity {
    public enum Status { DRAFT, PUBLISHED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    private OrganizerProfile owner;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false, length = 2000)
    private String description;
    @Column(nullable = false, length = 300)
    private String location;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.DRAFT;
    @ElementCollection
    @CollectionTable(name = "event_tags", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private Set<String> causeTags = new HashSet<>();

    protected Event() {}

    public Event(OrganizerProfile owner, String title, String description, String location,
                 Set<String> tags, Instant now) {
        this.owner = owner;
        created(now);
        replace(title, description, location, tags, now);
    }

    public void replace(String title, String description, String location, Set<String> tags, Instant now) {
        this.title = title;
        this.description = description;
        this.location = location;
        causeTags.clear();
        causeTags.addAll(tags);
        updated(now);
    }

    public void publish(Instant now) {
        status = Status.PUBLISHED;
        updated(now);
    }

    public Long getId() { return id; }
    public OrganizerProfile getOwner() { return owner; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Status getStatus() { return status; }
    public Set<String> getCauseTags() { return causeTags; }
}
