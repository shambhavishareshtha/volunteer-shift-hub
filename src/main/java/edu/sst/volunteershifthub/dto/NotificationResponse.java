package edu.sst.volunteershifthub.dto;

import java.time.Instant;

import edu.sst.volunteershifthub.entity.Notification;

public record NotificationResponse(long id, Notification.Type type, String message, long signupId,
                                   long shiftId, Instant createdAt, Instant readAt) {}
