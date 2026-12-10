package com.jobportal.file;

import com.jobportal.application.ApplicationRepository;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PayloadTooLargeException;
import com.jobportal.common.ServiceUnavailableException;
import com.jobportal.security.UserPrincipal;
import com.jobportal.user.Role;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Service handling PDF resume uploads and authorized short-lived signed URL generation.
 */
@Service
public class FileService {

    static final int MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;
    static final int SIGNED_URL_EXPIRY_SECONDS = 300;
    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};

    private final StorageClient storageClient;
    private final StorageProperties storageProperties;
    private final ResumeUrlParser resumeUrlParser;
    private final ApplicationRepository applicationRepository;

    public FileService(
            StorageClient storageClient,
            StorageProperties storageProperties,
            ResumeUrlParser resumeUrlParser,
            ApplicationRepository applicationRepository) {
        this.storageClient = storageClient;
        this.storageProperties = storageProperties;
        this.resumeUrlParser = resumeUrlParser;
        this.applicationRepository = applicationRepository;
    }

    public ResumeUploadResponse uploadResume(Long userId, MultipartFile file) {
        ensureStorageConfigured();
        validatePdfMetadata(file);

        byte[] bytes = readBoundedBytes(file);
        if (!hasPdfMagicBytes(bytes)) {
            throw new BadRequestException("File content is not a valid PDF");
        }

        String objectPath = userId + "/" + UUID.randomUUID() + ".pdf";
        storageClient.upload(objectPath, bytes);
        return new ResumeUploadResponse(resumeUrlParser.buildObjectUrl(objectPath));
    }

    public SignedUrlResponse createSignedUrl(UserPrincipal caller, String url) {
        ensureStorageConfigured();

        ResumeUrlParser.ParsedResumeUrl parsed = resumeUrlParser.parse(url)
                .orElseThrow(() -> new BadRequestException("Invalid resume URL"));

        boolean authorized = Objects.equals(parsed.ownerId(), caller.getId())
                || caller.getRole() == Role.ADMIN
                || (caller.getRole() == Role.RECRUITER
                        && applicationRepository.existsByResumeUrlAndJobCompanyRecruiterId(url, caller.getId()));
        if (!authorized) {
            throw new NotFoundException("Resume not found");
        }

        String signedUrl = storageClient.createSignedUrl(parsed.objectPath(), SIGNED_URL_EXPIRY_SECONDS);
        return new SignedUrlResponse(signedUrl, SIGNED_URL_EXPIRY_SECONDS);
    }

    private void ensureStorageConfigured() {
        if (!storageProperties.isConfigured()) {
            throw new ServiceUnavailableException("File storage is not configured");
        }
    }

    private void validatePdfMetadata(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Resume file is required");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.trim().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new BadRequestException("Resume file must be a PDF");
        }
        String contentType = file.getContentType();
        if (contentType == null || !MediaType.APPLICATION_PDF_VALUE.equalsIgnoreCase(contentType.trim())) {
            throw new BadRequestException("Resume content type must be application/pdf");
        }
    }

    private byte[] readBoundedBytes(MultipartFile file) {
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new PayloadTooLargeException("Resume file must not exceed 5 MB");
        }
        try (InputStream inputStream = file.getInputStream()) {
            byte[] bytes = inputStream.readNBytes(MAX_FILE_SIZE_BYTES + 1);
            if (bytes.length == 0) {
                throw new BadRequestException("Resume file must not be empty");
            }
            if (bytes.length > MAX_FILE_SIZE_BYTES) {
                throw new PayloadTooLargeException("Resume file must not exceed 5 MB");
            }
            return bytes;
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read resume file");
        }
    }

    private static boolean hasPdfMagicBytes(byte[] bytes) {
        if (bytes.length < PDF_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (bytes[i] != PDF_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }
}
