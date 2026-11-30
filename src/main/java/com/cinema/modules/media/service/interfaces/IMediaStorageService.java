package com.cinema.modules.media.service.interfaces;

import com.cinema.modules.media.enums.MediaPurpose;

public interface IMediaStorageService {

    boolean isConfigured();

    String uploadImage(MediaPurpose mediaPurpose, byte[] content, String filename);
}
