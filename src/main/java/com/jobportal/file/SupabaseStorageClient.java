package com.jobportal.file;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.jobportal.common.BadGatewayException;
import com.jobportal.common.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;

/**
 * {@link StorageClient} implementation calling the Supabase Storage REST API via {@link RestClient}.
 */
@Slf4j
@Component
public class SupabaseStorageClient implements StorageClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    private final StorageProperties properties;
    private final RestClient restClient;

    @Autowired
    public SupabaseStorageClient(StorageProperties properties) {
        this(properties, createRestClient());
    }

    SupabaseStorageClient(StorageProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public void upload(String path, byte[] bytes) {
        ensureConfigured();
        String endpoint = properties.objectBaseUrl() + "/" + path;
        try {
            restClient.post()
                    .uri(endpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.serviceKey())
                    .header("apikey", properties.serviceKey())
                    .header("x-upsert", "false")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(bytes)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.warn("Supabase storage upload failed with status {}", ex.getStatusCode().value());
            throw new BadGatewayException("Storage service unavailable");
        } catch (RestClientException ex) {
            log.warn("Supabase storage upload failed: {}", ex.getClass().getSimpleName());
            throw new BadGatewayException("Storage service unavailable");
        }
    }

    @Override
    public String createSignedUrl(String path, int expiresInSeconds) {
        ensureConfigured();
        String endpoint = properties.normalizedSupabaseUrl()
                + "/storage/v1/object/sign/"
                + properties.resumeBucket()
                + "/"
                + path;
        try {
            SupabaseSignResponse response = restClient.post()
                    .uri(endpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.serviceKey())
                    .header("apikey", properties.serviceKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new SignUrlPayload(expiresInSeconds))
                    .retrieve()
                    .body(SupabaseSignResponse.class);

            if (response == null) {
                throw new BadGatewayException("Storage service unavailable");
            }
            return normalizeSignedUrl(response.signedUrl());
        } catch (RestClientResponseException ex) {
            log.warn("Supabase storage sign failed with status {}", ex.getStatusCode().value());
            throw new BadGatewayException("Storage service unavailable");
        } catch (RestClientException ex) {
            log.warn("Supabase storage sign failed: {}", ex.getClass().getSimpleName());
            throw new BadGatewayException("Storage service unavailable");
        }
    }

    private void ensureConfigured() {
        if (!properties.isConfigured()) {
            throw new ServiceUnavailableException("File storage is not configured");
        }
    }

    private String normalizeSignedUrl(String rawSignedUrl) {
        if (rawSignedUrl == null || rawSignedUrl.isBlank()) {
            throw new BadGatewayException("Storage service unavailable");
        }
        String pathAndQuery = extractPathAndQuery(rawSignedUrl.trim());
        if (!pathAndQuery.startsWith("/")) {
            pathAndQuery = "/" + pathAndQuery;
        }
        if (!pathAndQuery.startsWith("/storage/v1/")) {
            pathAndQuery = "/storage/v1" + pathAndQuery;
        }
        return properties.normalizedSupabaseUrl() + pathAndQuery;
    }

    private String extractPathAndQuery(String value) {
        if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//")) {
            try {
                URI uri = URI.create(value);
                String path = uri.getRawPath();
                if (path == null || path.isBlank()) {
                    throw new BadGatewayException("Storage service unavailable");
                }
                String query = uri.getRawQuery();
                return (query == null || query.isBlank()) ? path : path + "?" + query;
            } catch (IllegalArgumentException ex) {
                throw new BadGatewayException("Storage service unavailable");
            }
        }
        return value;
    }

    private static RestClient createRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    private record SignUrlPayload(int expiresIn) {
    }

    private record SupabaseSignResponse(
            @JsonProperty("signedURL")
            @JsonAlias("signedUrl")
            String signedUrl
    ) {
    }
}
