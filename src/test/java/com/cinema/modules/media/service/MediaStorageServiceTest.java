package com.cinema.modules.media.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.CloudinaryProperties;
import com.cinema.modules.media.enums.MediaPurpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MediaStorageServiceTest {

    private static final String UPLOAD_URL = "https://api.cloudinary.com/v1_1/demo/image/upload";

    private MockRestServiceServer mockRestServiceServer;
    private MediaStorageService mediaStorageService;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        CloudinaryProperties cloudinaryProperties = new CloudinaryProperties("demo", "key", "secret");
        mediaStorageService = new MediaStorageService(
                new MediaUploadService(
                        cloudinaryProperties, Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)),
                cloudinaryProperties,
                restClientBuilder.build());
    }

    private static org.hamcrest.Matcher<String> containsField(String name) {
        return org.hamcrest.Matchers.containsString("name=\"" + name + "\"");
    }

    @Test
    void sendsASignedUploadAndReturnsTheSecureUrl() {
        mockRestServiceServer.expect(requestTo(UPLOAD_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsField("signature")))
                .andExpect(content().string(containsField("folder")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("filename=\"A.png\"")))
                .andRespond(withSuccess("{\"secure_url\":\"https://res/a.png\"}", MediaType.APPLICATION_JSON));

        String secureUrl = mediaStorageService.uploadImage(MediaPurpose.PROMOTION_THUMBNAIL, new byte[] {1}, "A.png");

        assertEquals("https://res/a.png", secureUrl);
        mockRestServiceServer.verify();
    }

    @Test
    void aFailedUploadBecomesAReadableError() {
        mockRestServiceServer.expect(requestTo(UPLOAD_URL)).andRespond(withServerError());

        AppException appException = assertThrows(AppException.class, () ->
                mediaStorageService.uploadImage(MediaPurpose.PROMOTION_THUMBNAIL, new byte[] {1}, "A.png"));

        assertEquals("MEDIA_UPLOAD_FAILED", appException.getErrorCode());
    }
}
