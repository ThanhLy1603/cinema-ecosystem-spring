package com.cinema.modules.media.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.CloudinaryProperties;
import com.cinema.modules.media.dto.response.UploadSignatureResponse;
import com.cinema.modules.media.enums.MediaPurpose;
import com.cinema.modules.media.service.interfaces.IMediaStorageService;
import com.cinema.modules.media.service.interfaces.IMediaUploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MediaStorageService implements IMediaStorageService {

    private static final Set<String> UPLOADER_ROLES = Set.of("ROLE_ADMIN");

    private final IMediaUploadService mediaUploadService;
    private final CloudinaryProperties cloudinaryProperties;
    private final RestClient mediaRestClient;

    @Override
    public boolean isConfigured() {
        return cloudinaryProperties.isConfigured();
    }

    @Override
    public String uploadImage(MediaPurpose mediaPurpose, byte[] content, String filename) {
        UploadSignatureResponse uploadSignatureResponse =
                mediaUploadService.createUploadSignature(mediaPurpose, UPLOADER_ROLES);
        MultiValueMap<String, Object> formFields = new LinkedMultiValueMap<>();
        formFields.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        formFields.add("api_key", uploadSignatureResponse.apiKey());
        formFields.add("timestamp", String.valueOf(uploadSignatureResponse.timestamp()));
        formFields.add("signature", uploadSignatureResponse.signature());
        formFields.add("folder", uploadSignatureResponse.folder());
        formFields.add("allowed_formats", String.join(",", uploadSignatureResponse.allowedFormats()));
        try {
            Map<String, Object> uploadResult = mediaRestClient.post()
                    .uri(uploadSignatureResponse.uploadUrl())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(formFields)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
            if (uploadResult != null && uploadResult.get("secure_url") instanceof String secureUrl) {
                return secureUrl;
            }
            throw uploadFailed();
        } catch (RestClientException restClientException) {
            throw uploadFailed();
        }
    }

    private static AppException uploadFailed() {
        return new AppException(
                "Không tải được ảnh lên kho ảnh", HttpStatus.BAD_GATEWAY, "MEDIA_UPLOAD_FAILED");
    }
}
