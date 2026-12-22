package edu.sst.volunteershifthub.dto;

import java.time.Instant;

public record AvatarResponse(String url, String contentType, long byteSize, Instant updatedAt) {}
