package com.intentcoral.activities;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One CRM activity (note, call, email, meeting) about a contact.
 * Stored as a MongoDB document: append-heavy and schema-flexible (see "metadata").
 * The compound index matches the main query: "activities for contact X, newest first".
 */
@Document(collection = "activities")
@CompoundIndex(name = "contact_created_idx", def = "{'contactId': 1, 'createdAt': -1}")
public class Activity {

    public enum Type { NOTE, CALL, EMAIL, MEETING }

    @Id
    private String id;
    private long contactId;          // references contacts-api (another service's database)
    private Type type;
    private String body;
    private Map<String, Object> metadata = new HashMap<>();  // free-form, e.g. {"durationSec": 300}
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public long getContactId() { return contactId; }
    public void setContactId(long contactId) { this.contactId = contactId; }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public Map<String, Object> getMetadata() { return metadata; }
    public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
