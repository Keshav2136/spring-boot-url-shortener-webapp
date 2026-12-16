package com.keshav.shortener;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class WebControllerTest {
    @Autowired MockMvc mvc;

    @Test void homeRendersDashboard() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
           .andExpect(content().string(containsString("URL Shortener")))
           .andExpect(content().string(containsString("Shorten a URL")));
    }
    @Test void formCreatesLinkRedirectAndApiStillWork() throws Exception {
        mvc.perform(post("/links").param("url", "https://example.com/web-ui-target")
                .param("alias", "web-ui-test")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/")).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-ui-test")));
        mvc.perform(get("/web-ui-test")).andExpect(status().is3xxRedirection())
           .andExpect(redirectedUrl("https://example.com/web-ui-target"));
        mvc.perform(get("/api/links/web-ui-test/stats")).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-ui-test")));
        mvc.perform(get("/healthz")).andExpect(status().isOk());
    }
}
