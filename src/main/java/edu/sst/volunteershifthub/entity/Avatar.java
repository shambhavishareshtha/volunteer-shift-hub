package edu.sst.volunteershifthub.entity;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "avatars")
public class Avatar {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;
    @Column(nullable = false, length = 36)
    private String storageKey;
    @Column(nullable = false, length = 16)
    private String contentType;
    @Column(nullable = false)
    private long byteSize;
    @Column(nullable = false)
    private Instant updatedAt;

    protected Avatar() {}

    public Avatar(Account account) {
        this.account = account;
    }

    public void replace(String storageKey, String contentType, long byteSize, Instant now) {
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.byteSize = byteSize;
        this.updatedAt = now;
    }

    public String getStorageKey() { return storageKey; }
    public String getContentType() { return contentType; }
    public long getByteSize() { return byteSize; }
    public Instant getUpdatedAt() { return updatedAt; }
}
