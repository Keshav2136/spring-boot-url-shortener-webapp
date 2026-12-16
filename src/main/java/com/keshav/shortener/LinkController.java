package com.keshav.shortener;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class LinkController {
    private final LinkService service;
    public LinkController(LinkService service) { this.service = service; }

    public record CreateRequest(@NotBlank @Size(max = 2048) String url, String alias, Integer expiresInDays) {}

    @GetMapping("/healthz")
    public Map<String, String> health() { return Map.of("status", "ok"); }

    @PostMapping("/api/links")
    public ResponseEntity<LinkService.Link> create(@Valid @RequestBody CreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(req.url(), req.alias(), req.expiresInDays()));
    }

    @GetMapping("/api/links")
    public List<LinkService.Link> list() { return service.list(); }

    @GetMapping("/api/links/{code}/stats")
    public LinkService.Link stats(@PathVariable String code) { return service.stats(code); }

    @DeleteMapping("/api/links/{code}")
    public ResponseEntity<Void> delete(@PathVariable String code) {
        service.delete(code);
        return ResponseEntity.noContent().build();
    }

    /** Short-link redirect: GET /{code} -> 302 to the target, counting the click. */
    @GetMapping("/{code:[A-Za-z0-9_-]{3,32}}")
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        LinkService.Link link = service.resolve(code);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(link.url())).build();
    }

    @ExceptionHandler(LinkService.NotFoundException.class)
    public ResponseEntity<Map<String, String>> notFound(LinkService.NotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
    @ExceptionHandler(LinkService.ConflictException.class)
    public ResponseEntity<Map<String, String>> conflict(LinkService.ConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
