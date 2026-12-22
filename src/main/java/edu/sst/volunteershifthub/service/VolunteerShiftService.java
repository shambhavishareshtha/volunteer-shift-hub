package edu.sst.volunteershifthub.service;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import edu.sst.volunteershifthub.dto.*;
import edu.sst.volunteershifthub.entity.*;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.*;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VolunteerShiftService {
    private final VolunteerShiftRepository shifts;
    private final OrganizerProfileRepository profiles;
    private final EventRepository events;
    private final SignupRepository signups;
    private final NotificationRepository notifications;
    private final Clock clock;

    public VolunteerShiftService(VolunteerShiftRepository shifts, OrganizerProfileRepository profiles,
                                 EventRepository events, SignupRepository signups,
                                 NotificationRepository notifications, Clock clock) {
        this.shifts = shifts;
        this.profiles = profiles;
        this.events = events;
        this.signups = signups;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public VolunteerShiftResponse create(Caller caller, VolunteerShiftCreateRequest request) {
        caller.requireRole(Account.Role.ORGANIZER);
        Event event = events.findById(request.eventId()).orElseThrow(() -> ApiException.missing("Event"));
        OrganizerProfile owner = event.getOwner();
        caller.requireOwner(owner.getAccount().getId());
        Instant now = clock.instant();
        ShiftRules.validateSchedule(request.startsAt(), request.endsAt(), request.capacity());
        ShiftRules.requireFutureStart(request.startsAt(), now);
        VolunteerShift shift = new VolunteerShift(owner, event, Input.text(request.title(), "title"),
                Input.text(request.description(), "description"), Input.tags(request.causeTags()), request.startsAt(),
                request.endsAt(), request.capacity(), now);
        return response(shifts.save(shift), 0);
    }

    public List<VolunteerShiftResponse> findAll(Caller caller) {
        List<VolunteerShift> visible = shifts.findVisible(caller.accountId(), clock.instant());
        return visible.stream().map(responseMapper(visible)).toList();
    }

    public VolunteerShiftResponse findById(Caller caller, long id) {
        VolunteerShift shift = shifts.findById(id).orElseThrow(() -> ApiException.missing("Shift"));
        if (!caller.owns(shift.getOwner().getAccount().getId())
                && !ShiftRules.isUpcomingPublished(shift, clock.instant())
                && !signups.existsByShift_IdAndVolunteer_Id(id, caller.accountId())) {
            throw ApiException.missing("Shift");
        }
        return response(shift, confirmedCount(id));
    }

    @Transactional
    public VolunteerShiftResponse replace(Caller caller, long id, VolunteerShiftReplaceRequest request) {
        VolunteerShift shift = lockOwned(caller, id);
        return update(shift, request.title(), request.description(), request.causeTags(), request.startsAt(),
                request.endsAt(), request.capacity());
    }

    @Transactional
    public VolunteerShiftResponse patch(Caller caller, long id, VolunteerShiftPatchRequest request) {
        VolunteerShift shift = lockOwned(caller, id);
        return update(shift, request.title() == null ? shift.getTitle() : request.title(),
                request.description() == null ? shift.getDescription() : request.description(),
                request.causeTags() == null ? shift.getCauseTags() : request.causeTags(),
                request.startsAt() == null ? shift.getStartsAt() : request.startsAt(),
                request.endsAt() == null ? shift.getEndsAt() : request.endsAt(),
                request.capacity() == null ? shift.getCapacity() : request.capacity());
    }

    public List<VolunteerShiftResponse> searchByTag(Caller caller, String tag) {
        List<VolunteerShift> visible = shifts.findDistinctByTag(Input.tag(tag), caller.accountId(), clock.instant());
        return visible.stream().map(responseMapper(visible)).toList();
    }

    public List<VolunteerShiftResponse> findByOwnerId(Caller caller, long ownerId) {
        if (!profiles.existsById(ownerId)) {
            throw ApiException.missing("Organizer profile");
        }
        List<VolunteerShift> visible = shifts.findByOwner_Id(ownerId, caller.accountId(), clock.instant());
        return visible.stream().map(responseMapper(visible)).toList();
    }

    public PageResponse<VolunteerShiftResponse> discover(String tag, OffsetDateTime from, OffsetDateTime to,
                                                         int page, int size) {
        Input.DiscoveryFilter filter = Input.DiscoveryFilter.of(tag, from, to);
        Page<VolunteerShift> results = shifts.discover(filter.tag(), clock.instant(), filter.from(), filter.to(),
                Input.page(page, size, Sort.by("startsAt", "id")));
        return PageResponse.from(results.map(responseMapper(results.getContent())));
    }

    @Transactional
    public VolunteerShiftResponse cancel(Caller caller, long id) {
        VolunteerShift shift = lockOwned(caller, id);
        if (shift.getStatus() == VolunteerShift.Status.CANCELLED) {
            return response(shift, 0);
        }
        ShiftRules.requireOpen(shift);
        Instant now = clock.instant();
        shift.cancel(now);
        for (Signup signup : signups.findAllByShift_IdAndStatusOrderByIdAsc(id, Signup.Status.CONFIRMED)) {
            signup.cancel(Signup.CancellationReason.SHIFT_CANCELLED, now);
            notifications.save(new Notification(signup, now));
        }
        return response(shift, 0);
    }

    @Transactional
    public VolunteerShiftResponse complete(Caller caller, long id) {
        VolunteerShift shift = lockOwned(caller, id);
        if (shift.getStatus() == VolunteerShift.Status.COMPLETED) {
            return response(shift, 0);
        }
        ShiftRules.requireOpen(shift);
        Instant now = clock.instant();
        if (!now.isAfter(shift.getEndsAt())) {
            throw ApiException.conflict("SHIFT_NOT_ENDED", "The shift can be completed after its end time.");
        }
        shift.complete(now);
        return response(shift, 0);
    }

    private VolunteerShift lockOwned(Caller caller, long id) {
        caller.requireRole(Account.Role.ORGANIZER);
        VolunteerShift shift = shifts.lockById(id).orElseThrow(() -> ApiException.missing("Shift"));
        caller.requireOwner(shift.getOwner().getAccount().getId());
        return shift;
    }

    private VolunteerShiftResponse update(VolunteerShift shift, String title, String description, Collection<String> tags,
                                          Instant startsAt, Instant endsAt, int capacity) {
        ShiftRules.requireOpen(shift);
        ShiftRules.validateSchedule(startsAt, endsAt, capacity);
        Instant now = clock.instant();
        long confirmed = confirmedCount(shift.getId());
        if (!startsAt.equals(shift.getStartsAt()) || !endsAt.equals(shift.getEndsAt())) {
            if (confirmed > 0) {
                throw ApiException.conflict("SCHEDULE_HAS_SIGNUPS", "Cancel and replace a shift with confirmed sign-ups.");
            }
            ShiftRules.requireFutureStart(startsAt, now);
        }
        if (capacity < confirmed) {
            throw ApiException.conflict("CAPACITY_BELOW_SIGNUPS", "Capacity cannot be below confirmed sign-ups.");
        }
        shift.replace(Input.text(title, "title"), Input.text(description, "description"), Input.tags(tags),
                startsAt, endsAt, capacity, now);
        return response(shift, confirmed);
    }

    private long confirmedCount(long id) {
        return signups.countByShift_IdAndStatus(id, Signup.Status.CONFIRMED);
    }

    private Function<VolunteerShift, VolunteerShiftResponse> responseMapper(List<VolunteerShift> rows) {
        if (rows.isEmpty()) {
            return shift -> response(shift, 0);
        }
        Map<Long, Long> counts = signups.countConfirmed(rows.stream().map(VolunteerShift::getId).toList())
                .stream().collect(Collectors.toMap(SignupRepository.ShiftCount::getShiftId,
                        SignupRepository.ShiftCount::getConfirmed));
        return shift -> response(shift, counts.getOrDefault(shift.getId(), 0L));
    }

    private static VolunteerShiftResponse response(VolunteerShift shift, long confirmed) {
        long remaining = shift.getStatus() == VolunteerShift.Status.OPEN ? shift.getCapacity() - confirmed : 0;
        return new VolunteerShiftResponse(shift.getId(), shift.getOwner().getId(), shift.getEvent().getId(),
                shift.getTitle(), shift.getDescription(), shift.getCauseTags().stream().sorted().toList(),
                shift.getStartsAt(), shift.getEndsAt(), shift.getCapacity(), Math.max(0, remaining),
                shift.getStatus(), shift.getCreatedAt(), shift.getUpdatedAt());
    }
}
