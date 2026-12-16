package com.keshav.shortener;
import jakarta.persistence.*;
import java.time.Instant;

/** JPA row for a short link. Default profile: in-memory H2.
 *  Postgres profile: PostgreSQL/Supabase, so links survive restarts. */
@Entity
@Table(name = "links")
public class LinkEntity {
    @Id @Column(length = 32)
    public String code;
    @Column(nullable = false, length = 2048)
    public String url;
    public long clicks;
    @Column(nullable = false)
    public Instant createdAt;
    public Instant expiresAt;

    protected LinkEntity() {}
    public LinkEntity(String code, String url, Instant createdAt, Instant expiresAt) {
        this.code = code; this.url = url; this.createdAt = createdAt; this.expiresAt = expiresAt;
    }
    LinkService.Link toRecord() { return new LinkService.Link(code, url, clicks, createdAt, expiresAt); }
}
