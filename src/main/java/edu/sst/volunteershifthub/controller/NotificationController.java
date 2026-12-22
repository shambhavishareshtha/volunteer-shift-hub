package edu.sst.volunteershifthub.controller;

import edu.sst.volunteershifthub.dto.NotificationResponse;
import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.NotificationService;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public PageResponse<NotificationResponse> list(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "false") boolean unread, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notifications.list(Caller.from(principal), unread, page, size);
    }

    @PostMapping("/{id}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return notifications.markRead(Caller.from(principal), id);
    }
}
