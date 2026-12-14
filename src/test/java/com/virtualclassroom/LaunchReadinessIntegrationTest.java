package com.virtualclassroom;

import com.virtualclassroom.repository.ContactMessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LaunchReadinessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ContactMessageRepository contactMessageRepository;

    @Test
    void publicSeoEndpointsReturnExpectedMetadata() throws Exception {
        mockMvc.perform(get("/robots.txt"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sitemap:")));

        mockMvc.perform(get("/sitemap.xml"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/xml"))
                .andExpect(content().string(containsString("<urlset")))
                .andExpect(content().string(containsString("/contact</loc>")));
    }

    @Test
    void contactFormPersistsValidInquiryAndRejectsInvalidEmail() throws Exception {
        long before = contactMessageRepository.count();

        mockMvc.perform(post("/contact")
                        .with(csrf())
                        .param("name", "Aarav Mehta")
                        .param("email", "not-an-email")
                        .param("category", "GENERAL")
                        .param("subject", "Test")
                        .param("message", "Invalid email check"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/contact"));
        assertEquals(before, contactMessageRepository.count());

        mockMvc.perform(post("/contact")
                        .with(csrf())
                        .param("name", "Aarav Mehta")
                        .param("email", "aarav@example.com")
                        .param("category", "TECHNICAL")
                        .param("subject", "Portal Feedback")
                        .param("message", "Everything works smoothly on mobile."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/contact?sent"));

        assertEquals(before + 1, contactMessageRepository.count());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanViewMessagesAndDownloadDatabaseBackup() throws Exception {
        mockMvc.perform(get("/admin/messages"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Submitted Contact")));

        byte[] zip = mockMvc.perform(get("/admin/backup/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".zip")))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        assertTrue(zip.length > 100);
        assertEquals('P', (char) zip[0]);
        assertEquals('K', (char) zip[1]);
    }
}
