package com.intentcoral.activities;

import java.net.URI;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/activities")
public class ActivityController {

    private final ActivityRepository repo;
    private final ContactsClient contacts;

    public ActivityController(ActivityRepository repo, ContactsClient contacts) {
        this.repo = repo;
        this.contacts = contacts;
    }

    @PostMapping
    public ResponseEntity<Activity> create(@Valid @RequestBody ActivityRequest req) {
        if (!contacts.contactExists(req.contactId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "contact " + req.contactId() + " not found");
        }
        Activity a = new Activity();
        a.setContactId(req.contactId());
        a.setType(req.type());
        a.setBody(req.body());
        if (req.metadata() != null) a.setMetadata(req.metadata());
        Activity saved = repo.save(a);
        return ResponseEntity.created(URI.create("/activities/" + saved.getId())).body(saved);
    }

    @GetMapping
    public Map<String, Object> listForContact(@RequestParam long contactId,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        size = Math.max(1, Math.min(size, 100));
        Page<Activity> result = repo.findByContactIdOrderByCreatedAtDesc(contactId, PageRequest.of(page, size));
        return Map.of("items", result.getContent(), "total", result.getTotalElements(),
                "page", page, "size", size);
    }

    @GetMapping("/{id}")
    public Activity get(@PathVariable String id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "activity not found"));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        if (!repo.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "activity not found");
        repo.deleteById(id);
    }

    @ExceptionHandler(ContactsClient.ContactsUnavailableException.class)
    public ResponseEntity<Map<String, String>> contactsDown(ContactsClient.ContactsUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "contacts-api unavailable", "detail", String.valueOf(e.getMessage())));
    }
}
