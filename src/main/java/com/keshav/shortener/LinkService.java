package com.keshav.shortener;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * URL shortener: base62 codes, optional custom alias and expiry, click
 * counting. In Spring, backed by JPA (in-memory H2 by default, real
 * PostgreSQL/Supabase under the `postgres` profile); the no-arg
 * constructor keeps a plain in-memory map for unit tests.
 */
@Service
public class LinkService {
    public record Link(String code, String url, long clicks, Instant createdAt, Instant expiresAt) {}
    public static class ConflictException extends RuntimeException { public ConflictException(String m){super(m);} }
    public static class NotFoundException extends RuntimeException { public NotFoundException(String m){super(m);} }

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private final LinkRepository repository; // null in unit-test mode
    private final Map<String, Link> links = new ConcurrentHashMap<>();
    private final AtomicLong seq = new AtomicLong(1000);

    public LinkService() { this.repository = null; }

    @Autowired
    public LinkService(LinkRepository repository) { this.repository = repository; }

    private boolean exists(String code) {
        return repository != null ? repository.existsById(code) : links.containsKey(code);
    }

    @Transactional
    public synchronized Link create(String url, String alias, Integer expiresInDays) {
        validateUrl(url);
        if (expiresInDays != null && (expiresInDays < 1 || expiresInDays > 3650))
            throw new IllegalArgumentException("expiresInDays must be 1..3650");
        String code;
        if (alias != null && !alias.isBlank()) {
            if (!alias.matches("[A-Za-z0-9_-]{3,32}"))
                throw new IllegalArgumentException("alias must be 3-32 chars of A-Za-z0-9_-");
            code = alias;
            if (exists(code)) throw new ConflictException("alias already taken: " + code);
        } else {
            // Skips codes already in the store, so a restart against a
            // persistent database cannot reissue a live code.
            do { code = encode(seq.incrementAndGet()); } while (exists(code));
        }
        Instant now = Instant.now();
        Instant expiresAt = expiresInDays == null ? null : now.plus(expiresInDays, ChronoUnit.DAYS);
        if (repository != null) {
            return repository.save(new LinkEntity(code, url, now, expiresAt)).toRecord();
        }
        Link link = new Link(code, url, 0, now, expiresAt);
        if (links.putIfAbsent(code, link) != null) throw new ConflictException("alias already taken: " + code);
        return link;
    }

    /** Resolve and count one click. Expired links behave as not found and are evicted.
     *  Synchronized so click increments are not lost on this instance; a
     *  multi-instance deployment should use an atomic UPDATE ... clicks+1. */
    @Transactional
    public synchronized Link resolve(String code) {
        if (repository != null) {
            LinkEntity entity = repository.findById(code)
                    .orElseThrow(() -> new NotFoundException("unknown code: " + code));
            if (entity.expiresAt != null && Instant.now().isAfter(entity.expiresAt)) {
                repository.delete(entity);
                throw new NotFoundException("expired code: " + code);
            }
            entity.clicks++;
            return repository.save(entity).toRecord();
        }
        Link link = links.get(code);
        if (link == null) throw new NotFoundException("unknown code: " + code);
        if (link.expiresAt() != null && Instant.now().isAfter(link.expiresAt())) {
            links.remove(code);
            throw new NotFoundException("expired code: " + code);
        }
        Link clicked = new Link(link.code(), link.url(), link.clicks() + 1, link.createdAt(), link.expiresAt());
        links.put(code, clicked);
        return clicked;
    }

    public Link stats(String code) {
        if (repository != null) {
            return repository.findById(code).map(LinkEntity::toRecord)
                    .orElseThrow(() -> new NotFoundException("unknown code: " + code));
        }
        Link link = links.get(code);
        if (link == null) throw new NotFoundException("unknown code: " + code);
        return link;
    }

    public List<Link> list() {
        List<Link> all = repository != null
                ? repository.findAll().stream().map(LinkEntity::toRecord).toList()
                : List.copyOf(links.values());
        return all.stream().sorted(Comparator.comparing(Link::createdAt)).toList();
    }

    @Transactional
    public void delete(String code) {
        if (repository != null) {
            if (!repository.existsById(code)) throw new NotFoundException("unknown code: " + code);
            repository.deleteById(code);
            return;
        }
        if (links.remove(code) == null) throw new NotFoundException("unknown code: " + code);
    }

    static String encode(long n) {
        StringBuilder sb = new StringBuilder();
        while (n > 0) { sb.append(ALPHABET.charAt((int)(n % 62))); n /= 62; }
        return sb.reverse().toString();
    }

    private static void validateUrl(String url) {
        if (url == null || url.isBlank() || url.length() > 2048)
            throw new IllegalArgumentException("url is required and must be <= 2048 chars");
        URI uri;
        try { uri = URI.create(url.trim()); } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("url is not a valid URI");
        }
        if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme()))
            throw new IllegalArgumentException("only http/https URLs are allowed");
        if (uri.getHost() == null) throw new IllegalArgumentException("url must have a host");
    }
}
