package edu.sst.volunteershifthub.service;

import java.time.Clock;

import edu.sst.volunteershifthub.dto.NotificationResponse;
import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.entity.Notification;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.NotificationRepository;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class NotificationService {
    private final NotificationRepository notifications;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    public PageResponse<NotificationResponse> list(Caller caller, boolean unread, int page, int size) {
        PageRequest request = Input.page(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Notification> inbox = unread
                ? notifications.findByRecipient_IdAndReadAtIsNull(caller.accountId(), request)
                : notifications.findByRecipient_Id(caller.accountId(), request);
        return PageResponse.from(inbox.map(NotificationService::response));
    }

    @Transactional
    public NotificationResponse markRead(Caller caller, long id) {
        Notification notification = notifications.lockOwned(id, caller.accountId())
                .orElseThrow(() -> ApiException.missing("Notification"));
        notification.markRead(clock.instant());
        return response(notification);
    }

    private static NotificationResponse response(Notification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getMessage(),
                notification.getSignup().getId(), notification.getSignup().getShift().getId(),
                notification.getCreatedAt(), notification.getReadAt());
    }
}
