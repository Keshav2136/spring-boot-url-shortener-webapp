package com.keshav.shortener;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Server-rendered web UI (Thymeleaf) over the same LinkService as the REST API. */
@Controller
public class WebController {
    private final LinkService service;
    public WebController(LinkService service) { this.service = service; }

    @GetMapping("/")
    public String home(Model model) {
        var links = service.list();
        model.addAttribute("links", links);
        model.addAttribute("totalClicks", links.stream().mapToLong(LinkService.Link::clicks).sum());
        return "index";
    }

    @PostMapping("/links")
    public String create(@RequestParam String url,
                         @RequestParam(required = false) String alias,
                         @RequestParam(required = false) Integer expiresInDays,
                         RedirectAttributes flash) {
        try {
            LinkService.Link link = service.create(url, alias == null || alias.isBlank() ? null : alias.trim(), expiresInDays);
            flash.addFlashAttribute("message", "Short link created: /" + link.code());
        } catch (RuntimeException e) { flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/";
    }

    @PostMapping("/links/{code}/delete")
    public String delete(@PathVariable String code, RedirectAttributes flash) {
        try { service.delete(code); flash.addFlashAttribute("message", "Link /" + code + " deleted."); }
        catch (RuntimeException e) { flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/";
    }
}
