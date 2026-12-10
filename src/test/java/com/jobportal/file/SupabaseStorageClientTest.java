package com.jobportal.file;

import com.jobportal.common.BadGatewayException;
import com.jobportal.common.ServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit tests for {@link SupabaseStorageClient} using {@link MockRestServiceServer} with no network calls.
 */
class SupabaseStorageClientTest {

    private static final String SUPABASE_URL = "https://proj.supabase.co";
    private static final String SERVICE_KEY = "test-service-role-key";
    private static final String BUCKET = "resumes";

    private MockRestServiceServer server;
    private SupabaseStorageClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        StorageProperties properties = new StorageProperties(SUPABASE_URL, SERVICE_KEY, BUCKET);
        client = new SupabaseStorageClient(properties, builder.build());
    }

    @Test
    void uploadSendsAuthHeadersXUpsertFalseAndPdfContentType() {
        byte[] pdfBytes = "%PDF-1.4\nhello".getBytes();
        String objectPath = "7/11111111-1111-1111-1111-111111111111.pdf";

        server.expect(requestTo(SUPABASE_URL + "/storage/v1/object/resumes/" + objectPath))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + SERVICE_KEY))
                .andExpect(header("apikey", SERVICE_KEY))
                .andExpect(header("x-upsert", "false"))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(pdfBytes))
                .andRespond(withSuccess("{\"Key\":\"resumes/" + objectPath + "\"}", MediaType.APPLICATION_JSON));

        client.upload(objectPath, pdfBytes);

        server.verify();
    }

    @Test
    void uploadNon2xxThrowsBadGatewayWithoutLeakingKeyOrBody() {
        byte[] pdfBytes = "%PDF-1.4\nhello".getBytes();
        String objectPath = "7/11111111-1111-1111-1111-111111111111.pdf";

        server.expect(requestTo(SUPABASE_URL + "/storage/v1/object/resumes/" + objectPath))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"internal upstream failure\"}"));

        assertThatThrownBy(() -> client.upload(objectPath, pdfBytes))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("Storage service unavailable");

        server.verify();
    }

    @Test
    void createSignedUrlNormalizesRelativePathToConfiguredHost() {
        String objectPath = "7/11111111-1111-1111-1111-111111111111.pdf";

        server.expect(requestTo(SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + SERVICE_KEY))
                .andExpect(header("apikey", SERVICE_KEY))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.expiresIn").value(300))
                .andRespond(withSuccess(
                        "{\"signedURL\":\"/object/sign/resumes/" + objectPath + "?token=signed-jwt\"}",
                        MediaType.APPLICATION_JSON
                ));

        String signedUrl = client.createSignedUrl(objectPath, 300);

        assertThat(signedUrl).isEqualTo(
                SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath + "?token=signed-jwt"
        );
        server.verify();
    }

    @Test
    void createSignedUrlRewritesForeignHostToConfiguredHost() {
        String objectPath = "7/11111111-1111-1111-1111-111111111111.pdf";

        server.expect(requestTo(SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"signedURL\":\"https://evil-host.example/storage/v1/object/sign/resumes/"
                                + objectPath + "?token=signed-jwt\"}",
                        MediaType.APPLICATION_JSON
                ));

        String signedUrl = client.createSignedUrl(objectPath, 300);

        assertThat(signedUrl).isEqualTo(
                SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath + "?token=signed-jwt"
        );
        server.verify();
    }

    @Test
    void createSignedUrlMissingFieldThrowsBadGateway() {
        String objectPath = "7/11111111-1111-1111-1111-111111111111.pdf";

        server.expect(requestTo(SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.createSignedUrl(objectPath, 300))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("Storage service unavailable");

        server.verify();
    }

    @Test
    void unconfiguredStorageThrowsServiceUnavailable() {
        SupabaseStorageClient unconfigured = new SupabaseStorageClient(
                new StorageProperties("", "", "resumes"),
                RestClient.builder().build()
        );

        assertThatThrownBy(() -> unconfigured.upload("7/id.pdf", "%PDF-".getBytes()))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("File storage is not configured");
    }
}
