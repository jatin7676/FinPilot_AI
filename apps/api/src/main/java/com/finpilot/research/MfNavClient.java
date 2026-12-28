package com.finpilot.research;

import java.net.URI;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class MfNavClient {
    private static final Logger logger = LoggerFactory.getLogger(MfNavClient.class);
    private final RestClient client;
    private final URI baseUri;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MfNavClient(@Value("${finpilot.mutual-funds.base-url:https://mfnav.in}") String baseUrl) {
        String normalizedBaseUrl = Objects.requireNonNull(baseUrl).replaceAll("/+$", "");
        this.baseUri = URI.create(normalizedBaseUrl);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(java.time.Duration.ofSeconds(5));
        requestFactory.setReadTimeout(java.time.Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    public JsonNode search(String query, int page, int pageSize) {
        return get(UriComponentsBuilder.fromPath("/api/funds/search")
                .queryParam("q", query).queryParam("page", page).queryParam("page_size", pageSize).build().encode().toUri());
    }

    public JsonNode categoryFunds(String categorySlug, int page, int pageSize) {
        return get(UriComponentsBuilder.fromPath("/api/categories/{category}/funds")
                .queryParam("active_only", true).queryParam("page", page).queryParam("page_size", pageSize)
                .buildAndExpand(categorySlug).encode().toUri());
    }

    public JsonNode fund(String schemeCode) {
        return get(UriComponentsBuilder.fromPath("/api/funds/{scheme}").buildAndExpand(schemeCode).encode().toUri());
    }

    public JsonNode navHistory(String schemeCode, String startDate, String endDate, int page, int pageSize) {
        URI uri = UriComponentsBuilder.fromPath("/api/nav/{scheme}").queryParam("start_date", startDate)
                .queryParam("end_date", endDate).queryParam("page", page).queryParam("page_size", pageSize)
                .buildAndExpand(schemeCode).encode().toUri();
        return get(uri);
    }

    private JsonNode get(URI uri) {
        URI target = uri.isAbsolute() ? uri : baseUri.resolve(uri);
        try {
            String body = client.get().uri(target).retrieve().body(String.class);
            if (body == null || body.isBlank()) throw new IllegalStateException("Empty response from mutual-fund data source.");
            return objectMapper.readTree(body);
        } catch (RestClientResponseException exception) {
            logger.warn("mfnav.in returned HTTP {} for {}", exception.getStatusCode().value(), target);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Mutual-fund data provider returned an error. Please try again shortly.");
        } catch (ResourceAccessException exception) {
            logger.warn("Could not connect to mfnav.in at {}: {}", target, exception.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Mutual-fund data provider could not be reached. Please try again shortly.");
        } catch (Exception exception) {
            logger.warn("Could not read mutual-fund data from {}: {}", target, exception.toString());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Mutual-fund data is temporarily unavailable. Please try again shortly.");
        }
    }
}
