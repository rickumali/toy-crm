package com.intentcoral.activities;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Synchronous REST call to contacts-api (service-to-service integration).
 * Short timeouts so a slow dependency can't tie up all our threads.
 * Next steps to talk about: retries with backoff, circuit breaker (Resilience4j), caching, async events.
 */
@Component
public class ContactsClient {

    private final RestClient rest;

    public ContactsClient(@Value("${contacts-api.url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.rest = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    /** @return true if the contact exists, false on 404. Throws ContactsUnavailableException otherwise. */
    public boolean contactExists(long contactId) {
        try {
            rest.get().uri("/contacts/{id}", contactId).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        } catch (HttpStatusCodeException e) {      // any other 4xx/5xx
            throw new ContactsUnavailableException("contacts-api returned " + e.getStatusCode());
        } catch (ResourceAccessException e) {      // connection refused, timeout, DNS...
            throw new ContactsUnavailableException(e.getMessage());
        }
    }

    public static class ContactsUnavailableException extends RuntimeException {
        public ContactsUnavailableException(String msg) { super(msg); }
    }
}
