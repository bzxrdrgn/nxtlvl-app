package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EmbedsTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired CourseSectionRepository sections;
    @Autowired ContentItemRepository items;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");
    static final RequestPostProcessor ALICE = user("alice@student.local").roles("STUDENT");

    @Test
    void youtubeLinksInTextBecomeVideos() {
        var parts = RichText.parts("Watch this first:\nhttps://youtu.be/dQw4w9WgXcQ?t=10\nThen <b>answer</b> https://www.youtube.com/watch?feature=x&v=aqz-KE-bpKQ please.");
        assertThat(parts).extracting(RichText.Part::youtubeId).containsExactly(null, "dQw4w9WgXcQ", null, "aqz-KE-bpKQ", null);
        assertThat(parts.get(2).text()).isEqualTo("Then <b>answer</b>");
        assertThat(RichText.parts("No video at https://example.com/watch?v=dQw4w9WgXcQ")).hasSize(1);
        assertThat(RichText.parts(null)).isEmpty();
    }

    @Test
    void assignmentsShowVideosAndPdfsInThePage() throws Exception {
        Course java = courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals("Java Fundamentals")).findFirst().orElseThrow();
        CourseSection week = sections.findByCourseIdOrderByPositionAscIdAsc(java.getId()).getFirst();

        mvc.perform(multipart("/admin/sections/{id}/items", week.getId())
                        .file(new MockMultipartFile("file", "film-notes.pdf", "application/pdf", "%PDF-1.4 test".getBytes()))
                        .param("type", "ASSIGNMENT").param("title", "Film essay")
                        .param("body", "Write 5-10 sentences about the film.\nhttps://www.youtube.com/watch?v=aqz-KE-bpKQ")
                        .param("youtube", "https://youtu.be/dQw4w9WgXcQ")
                        .with(csrf()).with(ADMIN))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
        ContentItem essay = items.findBySectionIdOrderByPositionAscIdAsc(week.getId()).stream()
                .filter(i -> i.getTitle().equals("Film essay")).findFirst().orElseThrow();
        assertThat(essay.getYoutubeId()).isEqualTo("dQw4w9WgXcQ");

        // A bad video link is refused; an empty one removes the video.
        mvc.perform(post("/admin/items/{id}/edit", essay.getId()).with(csrf()).with(ADMIN)
                .param("title", "Film essay").param("body", essay.getBody()).param("youtube", "https://vimeo.com/123"))
                .andExpect(flash().attributeExists("error"));

        mvc.perform(get("/student/items/{id}", essay.getId()).with(ALICE)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-yt=\"dQw4w9WgXcQ\"")))
                .andExpect(content().string(containsString("data-yt=\"aqz-KE-bpKQ\"")))
                .andExpect(content().string(containsString("i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg")))
                .andExpect(content().string(containsString("class=\"pdfview\"")))
                .andExpect(content().string(containsString("/vendor/pdfjs/")))
                .andExpect(content().string(containsString("Write 5-10 sentences about the film.")))
                .andExpect(content().string(not(containsString("https://www.youtube.com/watch?v=aqz-KE-bpKQ"))));
        String page = mvc.perform(get("/student/items/{id}", essay.getId()).with(ALICE)).andReturn().getResponse().getContentAsString();
        assertThat(page.split("data-yt=", -1)).hasSize(3); // exactly two players: the video field and the link in the text
        assertThat(page.split("class=\"pdfview\"", -1)).hasSize(2);
        // Items without a video or a PDF show neither.
        ContentItem reading = items.findBySectionIdOrderByPositionAscIdAsc(week.getId()).stream()
                .filter(i -> i.getType() == ContentType.ASSIGNMENT && i.getMaterial() == null && i.getYoutubeId() == null && !RichText.hasVideo(i.getBody()))
                .findFirst().orElseThrow();
        mvc.perform(get("/student/items/{id}", reading.getId()).with(ALICE)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("data-yt="))))
                .andExpect(content().string(not(containsString("class=\"pdfview\""))));
        mvc.perform(get("/admin/items/{id}", essay.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"pdfview\"")));
        mvc.perform(get("/student/courses/{id}", java.getId()).with(ALICE)).andExpect(status().isOk());

        mvc.perform(post("/admin/items/{id}/edit", essay.getId()).with(csrf()).with(ADMIN)
                .param("title", "Film essay").param("body", "No video now").param("youtube", ""))
                .andExpect(flash().attributeExists("success"));
        assertThat(items.findById(essay.getId()).orElseThrow().getYoutubeId()).isNull();
    }

    @Test
    void pdfJsIsServedByTheApp() throws Exception {
        mvc.perform(get("/vendor/pdfjs/pdf.min.mjs")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("javascript")));
        mvc.perform(get("/vendor/pdfjs/pdf.worker.min.mjs")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("javascript")));
        mvc.perform(get("/js/embeds.js")).andExpect(status().isOk());
    }
}
