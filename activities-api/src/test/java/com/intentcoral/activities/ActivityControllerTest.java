package com.intentcoral.activities;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web-layer test: Mongo and contacts-api are mocked, so no database is needed. */
@WebMvcTest(ActivityController.class)
class ActivityControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ActivityRepository repo;
    @MockitoBean ContactsClient contacts;

    private static final String BODY = "{\"contactId\":1,\"type\":\"NOTE\",\"body\":\"hello\"}";

    @Test
    void createsActivityWhenContactExists() throws Exception {
        when(contacts.contactExists(1L)).thenReturn(true);
        when(repo.save(any())).thenAnswer(inv -> { Activity a = inv.getArgument(0); a.setId("abc"); return a; });
        mvc.perform(post("/activities").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/activities/abc"))
                .andExpect(jsonPath("$.type").value("NOTE"));
    }

    @Test
    void returns404WhenContactMissing() throws Exception {
        when(contacts.contactExists(1L)).thenReturn(false);
        mvc.perform(post("/activities").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void returns503WhenContactsApiDown() throws Exception {
        when(contacts.contactExists(1L)).thenThrow(new ContactsClient.ContactsUnavailableException("down"));
        mvc.perform(post("/activities").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void returns400OnInvalidBody() throws Exception {
        mvc.perform(post("/activities").contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"NOTE\"}"))
                .andExpect(status().isBadRequest());
    }
}
