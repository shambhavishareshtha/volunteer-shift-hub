package edu.sst.volunteershifthub.service;

import java.time.Clock;
import java.time.OffsetDateTime;

import edu.sst.volunteershifthub.dto.EventDtos.*;
import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.entity.Event;
import edu.sst.volunteershifthub.entity.OrganizerProfile;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.EventRepository;
import edu.sst.volunteershifthub.repository.OrganizerProfileRepository;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventService {
    private final EventRepository events;
    private final OrganizerProfileRepository profiles;
    private final Clock clock;

    public EventService(EventRepository events, OrganizerProfileRepository profiles, Clock clock) {
        this.events = events;
        this.profiles = profiles;
        this.clock = clock;
    }

    @Transactional
    public Response create(Caller caller, SaveRequest request) {
        caller.requireRole(Account.Role.ORGANIZER);
        OrganizerProfile owner = profiles.findByAccount_Id(caller.accountId())
                .orElseThrow(() -> ApiException.missing("Organizer profile"));
        Event event = new Event(owner, Input.text(request.title(), "title"),
                Input.text(request.description(), "description"), Input.text(request.location(), "location"),
                Input.tags(request.causeTags()), clock.instant());
        return response(events.save(event));
    }

    public Response findById(Caller caller, long id) {
        Event event = events.findById(id).orElseThrow(() -> ApiException.missing("Event"));
        if (event.getStatus() == Event.Status.DRAFT && !caller.owns(event.getOwner().getAccount().getId())) {
            throw ApiException.missing("Event");
        }
        return response(event);
    }

    public PageResponse<Response> mine(Caller caller, int page, int size) {
        caller.requireRole(Account.Role.ORGANIZER);
        return PageResponse.from(events.findByOwner_Account_Id(caller.accountId(),
                Input.page(page, size, Sort.by("id"))).map(EventService::response));
    }

    public PageResponse<Response> discover(String tag, OffsetDateTime from, OffsetDateTime to, int page, int size) {
        Input.DiscoveryFilter filter = Input.DiscoveryFilter.of(tag, from, to);
        return PageResponse.from(events.discover(filter.tag(), filter.hasDates(), clock.instant(),
                filter.from(), filter.to(), Input.page(page, size, Sort.by("id"))).map(EventService::response));
    }

    @Transactional
    public Response replace(Caller caller, long id, SaveRequest request) {
        Event event = lockOwned(caller, id);
        event.replace(Input.text(request.title(), "title"), Input.text(request.description(), "description"),
                Input.text(request.location(), "location"), Input.tags(request.causeTags()), clock.instant());
        return response(event);
    }

    @Transactional
    public Response publish(Caller caller, long id) {
        Event event = lockOwned(caller, id);
        if (event.getStatus() == Event.Status.DRAFT) {
            event.publish(clock.instant());
        }
        return response(event);
    }

    private Event lockOwned(Caller caller, long id) {
        caller.requireRole(Account.Role.ORGANIZER);
        Event event = events.lockById(id).orElseThrow(() -> ApiException.missing("Event"));
        caller.requireOwner(event.getOwner().getAccount().getId());
        return event;
    }

    private static Response response(Event event) {
        return new Response(event.getId(), event.getOwner().getId(), event.getTitle(), event.getDescription(),
                event.getLocation(), event.getCauseTags().stream().sorted().toList(), event.getStatus(),
                event.getCreatedAt(), event.getUpdatedAt());
    }
}
