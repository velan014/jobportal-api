package com.jobportal.file;

import com.jobportal.application.ApplicationRepository;
import com.jobportal.common.BadGatewayException;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PayloadTooLargeException;
import com.jobportal.common.ServiceUnavailableException;
import com.jobportal.security.UserPrincipal;
import com.jobportal.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link FileService} and {@link ResumeUrlParser} using a mocked {@link StorageClient}.
 */
@ExtendWith(MockitoExtension.class)
class FileServiceTest {

    private static final String SUPABASE_URL = "https://proj.supabase.co";
    private static final String BUCKET = "resumes";
    private static final String VALID_UUID = "11111111-1111-1111-1111-111111111111";

    @Mock
    private StorageClient storageClient;

    @Mock
    private ApplicationRepository applicationRepository;

    private StorageProperties properties;
    private ResumeUrlParser resumeUrlParser;
    private FileService fileService;

    @BeforeEach
    void setUp() {
        properties = new StorageProperties(SUPABASE_URL, "test-service-key", BUCKET);
        resumeUrlParser = new ResumeUrlParser(properties);
        fileService = new FileService(storageClient, properties, resumeUrlParser, applicationRepository);
    }

    @Test
    void uploadValidPdfGeneratesUuidPathAndReturnsStableObjectUrl() {
        byte[] content = "%PDF-1.7\nresume-body".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "../../my-secret-name.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                content
        );

        ResumeUploadResponse response = fileService.uploadResume(7L, file);

        ArgumentCaptor<String> pathCaptor = ArgumentCaptor.forClass(String.class);
        verify(storageClient).upload(pathCaptor.capture(), eq(content));
        String uploadedPath = pathCaptor.getValue();

        assertThat(uploadedPath).matches("^7/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf$");
        assertThat(uploadedPath).doesNotContain("my-secret-name");
        assertThat(response.url()).isEqualTo(SUPABASE_URL + "/storage/v1/object/resumes/" + uploadedPath);
    }

    @Test
    void uploadEmptyFileThrowsBadRequest() {
        MockMultipartFile empty = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[0]
        );

        assertThatThrownBy(() -> fileService.uploadResume(7L, empty))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void uploadWrongContentTypeOrExtensionThrowsBadRequest() {
        byte[] content = "%PDF-1.4\ndata".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile wrongType = new MockMultipartFile(
                "file", "resume.pdf", MediaType.TEXT_PLAIN_VALUE, content
        );
        MockMultipartFile wrongExtension = new MockMultipartFile(
                "file", "resume.txt", MediaType.APPLICATION_PDF_VALUE, content
        );

        assertThatThrownBy(() -> fileService.uploadResume(7L, wrongType))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> fileService.uploadResume(7L, wrongExtension))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void uploadWrongMagicBytesThrowsBadRequest() {
        MockMultipartFile fakePdf = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "<html>not a pdf</html>".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> fileService.uploadResume(7L, fakePdf))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void uploadOver5MbThrowsPayloadTooLarge() {
        byte[] oversized = new byte[FileService.MAX_FILE_SIZE_BYTES + 1];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.UTF_8), 0, oversized, 0, 5);
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, oversized
        );

        assertThatThrownBy(() -> fileService.uploadResume(7L, file))
                .isInstanceOf(PayloadTooLargeException.class);
    }

    @Test
    void missingStorageConfigThrowsServiceUnavailable() {
        StorageProperties unconfigured = new StorageProperties("", "", BUCKET);
        FileService unconfiguredService = new FileService(
                storageClient, unconfigured, new ResumeUrlParser(unconfigured), applicationRepository
        );
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> unconfiguredService.uploadResume(7L, file))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("File storage is not configured");

        UserPrincipal caller = new UserPrincipal(7L, "s@example.com", "h", Role.STUDENT, false);
        assertThatThrownBy(() -> unconfiguredService.createSignedUrl(caller, SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("File storage is not configured");
    }

    @Test
    void storageFailurePropagatesBadGateway() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4\nok".getBytes(StandardCharsets.UTF_8)
        );
        doThrow(new BadGatewayException("Storage service unavailable"))
                .when(storageClient).upload(anyString(), any(byte[].class));

        assertThatThrownBy(() -> fileService.uploadResume(7L, file))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("Storage service unavailable");
    }

    @Test
    void createSignedUrlAllowedForOwnerAndAdmin() {
        String objectPath = "7/" + VALID_UUID + ".pdf";
        String objectUrl = SUPABASE_URL + "/storage/v1/object/resumes/" + objectPath;
        String signedUrl = SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath + "?token=abc";
        doReturn(signedUrl).when(storageClient).createSignedUrl(objectPath, 300);

        UserPrincipal owner = new UserPrincipal(7L, "owner@example.com", "h", Role.STUDENT, false);
        UserPrincipal admin = new UserPrincipal(1L, "admin@example.com", "h", Role.ADMIN, false);

        SignedUrlResponse ownerRes = fileService.createSignedUrl(owner, objectUrl);
        SignedUrlResponse adminRes = fileService.createSignedUrl(admin, objectUrl);

        assertThat(ownerRes.signedUrl()).isEqualTo(signedUrl);
        assertThat(ownerRes.expiresIn()).isEqualTo(300);
        assertThat(adminRes.signedUrl()).isEqualTo(signedUrl);
        assertThat(adminRes.expiresIn()).isEqualTo(300);
    }

    @Test
    void createSignedUrlAllowedForOwningRecruiterWhenApplicantSubmittedUrl() {
        String objectPath = "7/" + VALID_UUID + ".pdf";
        String objectUrl = SUPABASE_URL + "/storage/v1/object/resumes/" + objectPath;
        String signedUrl = SUPABASE_URL + "/storage/v1/object/sign/resumes/" + objectPath + "?token=abc";
        UserPrincipal recruiter = new UserPrincipal(9L, "rec@example.com", "h", Role.RECRUITER, false);

        doReturn(true).when(applicationRepository)
                .existsByResumeUrlAndJobCompanyRecruiterId(objectUrl, 9L);
        doReturn(signedUrl).when(storageClient).createSignedUrl(objectPath, 300);

        SignedUrlResponse response = fileService.createSignedUrl(recruiter, objectUrl);

        assertThat(response.signedUrl()).isEqualTo(signedUrl);
        assertThat(response.expiresIn()).isEqualTo(300);
    }

    @Test
    void createSignedUrlForAnotherUserThrowsNotFound() {
        String objectUrl = SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf";
        UserPrincipal otherStudent = new UserPrincipal(8L, "other@example.com", "h", Role.STUDENT, false);
        UserPrincipal recruiterWithoutApplication = new UserPrincipal(9L, "rec@example.com", "h", Role.RECRUITER, false);
        doReturn(false).when(applicationRepository)
                .existsByResumeUrlAndJobCompanyRecruiterId(objectUrl, 9L);

        assertThatThrownBy(() -> fileService.createSignedUrl(otherStudent, objectUrl))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> fileService.createSignedUrl(recruiterWithoutApplication, objectUrl))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createSignedUrlRejectsBadUrlsWithBadRequest() {
        UserPrincipal owner = new UserPrincipal(7L, "owner@example.com", "h", Role.STUDENT, false);

        String[] badUrls = {
                "https://evil.example.com/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf",
                SUPABASE_URL + "/storage/v1/object/resumes/7/../7/" + VALID_UUID + ".pdf",
                SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf?download=1",
                SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf#frag",
                SUPABASE_URL + "/storage/v1/object/resumes/7/%2e%2e/" + VALID_UUID + ".pdf",
                SUPABASE_URL + "/storage/v1/object/resumes/7\\" + VALID_UUID + ".pdf",
                SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf/extra",
                SUPABASE_URL + "/storage/v1/object/resumes/7/not-a-uuid.pdf"
        };

        for (String badUrl : badUrls) {
            assertThatThrownBy(() -> fileService.createSignedUrl(owner, badUrl))
                    .isInstanceOf(BadRequestException.class);
        }
    }
}
