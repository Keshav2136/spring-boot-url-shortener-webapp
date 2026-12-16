package com.keshav.shortener;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

/** In-memory URL shortener: base62 codes, optional custom alias and expiry, click counting. */
@Service
public class LinkService {
    public record Link(String code, String url, long clicks, Instant createdAt, Instant expiresAt) {}
    public static class ConflictException extends RuntimeException { public ConflictException(String m){super(m);} }
    public static class NotFoundException extends RuntimeException { public NotFoundException(String m){super(m);} }

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private final Map<String, Link> links = new ConcurrentHashMap<>();
    private final AtomicLong seq = new AtomicLong(1000);

    public Link create(String url, String alias, Integer expiresInDays) {
        validateUrl(url);
        if (expiresInDays != null && (expiresInDays < 1 || expiresInDays > 3650))
            throw new IllegalArgumentException("expiresInDays must be 1..3650");
        String code;
        if (alias != null && !alias.isBlank()) {
            if (!alias.matches("[A-Za-z0-9_-]{3,32}"))
                throw new IllegalArgumentException("alias must be 3-32 chars of A-Za-z0-9_-");
            code = alias;
            if (links.containsKey(code)) throw new ConflictException("alias already taken: " + code);
        } else {
            do { code = encode(seq.incrementAndGet()); } while (links.containsKey(code));
        }
        Instant now = Instant.now();
        Link link = new Link(code, url, 0, now,
                expiresInDays == null ? null : now.plus(expiresInDays, ChronoUnit.DAYS));
        if (links.putIfAbsent(code, link) != null) throw new ConflictException("alias already taken: " + code);
        return link;
    }

    /** Resolve and count one click. Expired links behave as not found and are evicted. */
    public Link resolve(String code) {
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
        Link link = links.get(code);
        if (link == null) throw new NotFoundException("unknown code: " + code);
        return link;
    }

    public List<Link> list() {
        return links.values().stream().sorted(Comparator.comparing(Link::createdAt)).toList();
    }

    public void delete(String code) {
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
