package com.keshav.shortener;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LinkServiceTest {
    @Test void createResolveCountsClicks() {
        LinkService s = new LinkService();
        var link = s.create("https://example.com/some/long/path", null, null);
        assertFalse(link.code().isBlank());
        assertEquals(0, s.stats(link.code()).clicks());
        assertEquals("https://example.com/some/long/path", s.resolve(link.code()).url());
        s.resolve(link.code());
        assertEquals(2, s.stats(link.code()).clicks());
    }
    @Test void customAliasAndConflict() {
        LinkService s = new LinkService();
        assertEquals("my-link", s.create("https://example.com", "my-link", 30).code());
        assertThrows(LinkService.ConflictException.class,
                () -> s.create("https://example.org", "my-link", null));
        assertThrows(IllegalArgumentException.class,
                () -> s.create("https://example.org", "x!", null));
    }
    @Test void rejectsNonHttpAndUnknown() {
        LinkService s = new LinkService();
        assertThrows(IllegalArgumentException.class, () -> s.create("javascript:alert(1)", null, null));
        assertThrows(IllegalArgumentException.class, () -> s.create("not a url", null, null));
        assertThrows(LinkService.NotFoundException.class, () -> s.resolve("nope123"));
    }
    @Test void deleteRemoves() {
        LinkService s = new LinkService();
        var link = s.create("https://example.com", null, null);
        s.delete(link.code());
        assertThrows(LinkService.NotFoundException.class, () -> s.stats(link.code()));
    }
}
