package edu.sst.volunteershifthub.service;

import java.time.Clock;
import java.time.Instant;

import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.dto.SignupResponse;
import edu.sst.volunteershifthub.entity.*;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.AccountRepository;
import edu.sst.volunteershifthub.repository.SignupRepository;
import edu.sst.volunteershifthub.repository.VolunteerShiftRepository;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SignupService {
    public record SignupConfirmed(long signupId, long shiftId) {}

    private final SignupRepository signups;
    private final VolunteerShiftRepository shifts;
    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SignupService(SignupRepository signups, VolunteerShiftRepository shifts, AccountRepository accounts,
                         ApplicationEventPublisher events, Clock clock) {
        this.signups = signups;
        this.shifts = shifts;
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public SignupResponse signup(Caller caller, long shiftId) {
        caller.requireRole(Account.Role.VOLUNTEER);
        VolunteerShift shift = shifts.lockById(shiftId).orElseThrow(() -> ApiException.missing("Shift"));
        Instant now = clock.instant();
        if (shift.getEvent().getStatus() != Event.Status.PUBLISHED) {
            throw ApiException.missing("Shift");
        }
        if (!ShiftRules.isUpcomingPublished(shift, now)) {
            throw ApiException.conflict("SHIFT_NOT_ELIGIBLE", "This shift is no longer accepting sign-ups.");
        }
        if (signups.existsByShift_IdAndVolunteer_IdAndStatus(shiftId, caller.accountId(), Signup.Status.CONFIRMED)) {
            throw ApiException.conflict("DUPLICATE_SIGNUP", "You already have a confirmed sign-up.");
        }
        if (signups.countByShift_IdAndStatus(shiftId, Signup.Status.CONFIRMED) >= shift.getCapacity()) {
            throw ApiException.conflict("SHIFT_FULL", "This shift has no places remaining.");
        }
        Account volunteer = accounts.getReferenceById(caller.accountId());
        Signup signup = signups.save(new Signup(volunteer, shift, now));
        events.publishEvent(new SignupConfirmed(signup.getId(), shiftId));
        return response(signup);
    }

    @Transactional
    public SignupResponse cancel(Caller caller, long shiftId, long signupId) {
        caller.requireRole(Account.Role.VOLUNTEER);
        VolunteerShift shift = shifts.lockById(shiftId).orElseThrow(() -> ApiException.missing("Sign-up"));
        Signup signup = signups.findByIdAndShift_IdAndVolunteer_Id(signupId, shiftId, caller.accountId())
                .orElseThrow(() -> ApiException.missing("Sign-up"));
        if (signup.getStatus() == Signup.Status.CANCELLED) {
            return response(signup);
        }
        Instant now = clock.instant();
        if (!ShiftRules.isUpcomingPublished(shift, now)) {
            throw ApiException.conflict("SHIFT_NOT_ELIGIBLE", "This sign-up can no longer be cancelled.");
        }
        signup.cancel(Signup.CancellationReason.VOLUNTEER, now);
        return response(signup);
    }

    public PageResponse<SignupResponse> mine(Caller caller, boolean upcoming, int page, int size) {
        caller.requireRole(Account.Role.VOLUNTEER);
        Page<Signup> signupsPage = upcoming
                ? signups.upcoming(caller.accountId(), clock.instant(), Input.page(page, size, Sort.by("shift.startsAt", "id")))
                : signups.findByVolunteer_Id(caller.accountId(),
                        Input.page(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return PageResponse.from(signupsPage.map(SignupService::response));
    }

    public PageResponse<SignupResponse> roster(Caller caller, long shiftId, int page, int size) {
        caller.requireRole(Account.Role.ORGANIZER);
        VolunteerShift shift = shifts.findById(shiftId).orElseThrow(() -> ApiException.missing("Shift"));
        caller.requireOwner(shift.getOwner().getAccount().getId());
        return PageResponse.from(signups.findByShift_Id(shiftId, Input.page(page, size, Sort.by("createdAt", "id")))
                .map(SignupService::response));
    }

    private static SignupResponse response(Signup signup) {
        VolunteerShift shift = signup.getShift();
        Account volunteer = signup.getVolunteer();
        return new SignupResponse(signup.getId(), shift.getId(), shift.getEvent().getId(), shift.getTitle(),
                shift.getStatus(), shift.getStartsAt(), shift.getEndsAt(), volunteer.getId(),
                volunteer.getDisplayName(), signup.getStatus(), signup.getCreatedAt(), signup.getCancelledAt(),
                signup.getCancellationReason());
    }
}
