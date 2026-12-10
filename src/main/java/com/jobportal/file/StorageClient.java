package com.jobportal.file;

/**
 * Abstraction over object storage operations for uploading files and creating signed download links.
 */
public interface StorageClient {

    void upload(String path, byte[] bytes);

    String createSignedUrl(String path, int expiresInSeconds);
}
