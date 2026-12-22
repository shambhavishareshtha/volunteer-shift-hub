package edu.sst.volunteershifthub.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.*;

@Entity
@Table(name = "organizer_profiles")
public class OrganizerProfile extends TimedEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;
    @Column(nullable = false, length = 150)
    private String organizationName;
    @Column(nullable = false, length = 254)
    private String email;
    @Column(nullable = false, length = 2000)
    private String mission;
    @ElementCollection
    @CollectionTable(name = "profile_tags", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private Set<String> causeTags = new HashSet<>();

    protected OrganizerProfile() {}

    public OrganizerProfile(Account account, String organizationName, String email, String mission,
                            Set<String> tags, Instant now) {
        this.account = account;
        created(now);
        replace(organizationName, email, mission, tags, now);
    }

    public void replace(String organizationName, String email, String mission, Set<String> tags, Instant now) {
        this.organizationName = organizationName;
        this.email = email;
        this.mission = mission;
        causeTags.clear();
        causeTags.addAll(tags);
        updated(now);
    }

    public Long getId() { return id; }
    public Account getAccount() { return account; }
    public String getOrganizationName() { return organizationName; }
    public String getEmail() { return email; }
    public String getMission() { return mission; }
    public Set<String> getCauseTags() { return causeTags; }
}
