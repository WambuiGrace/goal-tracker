package com.techmas.goal_tracker.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import jakarta.servlet.RequestDispatcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Page tests. The same MockMvc as the API tests, but now the answers are HTML:
// we check which template was used, and what text is on the page.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PageTest {

    @Autowired
    MockMvc mvc;

    @Test
    @DisplayName("add a goal from the form → redirect home, and it's on the list")
    void addGoal() throws Exception {
        // A form sends fields one by one (param), not JSON.
        mvc.perform(post("/goals").param("title", "Read 12 books").param("why", ""))
                .andExpect(status().is3xxRedirection())                          // 302
                .andExpect(redirectedUrl("/"));

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("goals"))                                 // goals.html
                .andExpect(content().string(containsString("Read 12 books")));
    }

    @Test
    @DisplayName("an empty title → the same page, with the error next to the field")
    void emptyTitle() throws Exception {
        mvc.perform(post("/goals").param("title", "  ").param("why", "Because"))
                .andExpect(status().isOk())                                      // no redirect
                .andExpect(view().name("goals"))
                .andExpect(content().string(containsString("title can&#39;t be empty")))
                .andExpect(content().string(containsString("Because")));         // what they typed is kept
    }

    @Test
    @DisplayName("check in from the goal page → the streak and the check-in show up")
    void checkIn() throws Exception {
        String page = goalPage();

        mvc.perform(post(page + "/check-ins").param("onTrack", "true").param("note", "Ran three times"))
                .andExpect(redirectedUrl(page))
                .andExpect(flash().attribute("message", "Checked in. See you next week!"));

        mvc.perform(get(page))
                .andExpect(view().name("goal"))
                .andExpect(content().string(containsString("Ran three times")))
                .andExpect(content().string(containsString("You&#39;ve checked in this week")))
                .andExpect(content().string(not(containsString("How did this week go?"))));   // form is gone
    }

    @Test
    @DisplayName("checking in twice → back to the page with the 409's message")
    void checkInTwice() throws Exception {
        String page = goalPage();
        mvc.perform(post(page + "/check-ins").param("onTrack", "true"));

        mvc.perform(post(page + "/check-ins").param("onTrack", "false"))
                .andExpect(redirectedUrl(page))
                .andExpect(flash().attribute("error", containsString("Already checked in")));
    }

    @Test
    @DisplayName("AI off → the goal page still works, with the fallback nudge")
    void fallbackNudge() throws Exception {
        mvc.perform(get(goalPage()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You haven&#39;t checked in yet.")))
                .andExpect(content().string(containsString("Plan my year")))
                .andExpect(content().string(containsString("Planning your year with AI")));   // the animation, hidden until it's tapped
    }

    @Test
    @DisplayName("a goal that doesn't exist → the 404 page")
    void missingGoal() throws Exception {
        mvc.perform(get("/goals/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void errorTemplate() throws Exception {
        // MockMvc does not perform the servlet container's automatic error dispatch.
        mvc.perform(get("/error").accept("text/html")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error"))
                .andExpect(content().string(containsString("Not found")))
                .andExpect(content().string(containsString("Back to your goals")));
    }

    @Test
    void invalidCheckIn() throws Exception {
        String page = goalPage();
        mvc.perform(post(page + "/check-ins").param("note", "Still working"))
                .andExpect(redirectedUrl(page))
                .andExpect(flash().attribute("error", "say whether you're on track (true or false)"));
        mvc.perform(get(page))
                .andExpect(content().string(containsString("How did this week go?")));
    }

    @Test
    void planningWithAiOff() throws Exception {
        String page = goalPage();
        mvc.perform(post(page + "/milestones"))
                .andExpect(redirectedUrl(page))
                .andExpect(flash().attribute("error", containsString("AI is switched off")));
    }

    @Test
    void userContentIsEscaped() throws Exception {
        String page = goalPage();
        mvc.perform(post(page + "/check-ins").param("onTrack", "true")
                        .param("note", "<script>alert(1)</script>"))
                .andExpect(redirectedUrl(page));
        mvc.perform(get(page))
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    // Adds a goal with the form, and returns the address of its page, like /goals/1.
    private String goalPage() throws Exception {
        mvc.perform(post("/goals").param("title", "Run a half marathon").param("why", ""));
        String home = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        // The newest goal's link is the last /goals/... on the home page.
        int at = home.lastIndexOf("href=\"/goals/");
        return home.substring(at + 6, home.indexOf('"', at + 6));
    }
}
