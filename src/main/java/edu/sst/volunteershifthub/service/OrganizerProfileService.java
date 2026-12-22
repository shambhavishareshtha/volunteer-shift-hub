package edu.sst.volunteershifthub.service;

import java.time.Clock;
import java.util.Collection;
import java.util.List;

import edu.sst.volunteershifthub.dto.*;
import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.entity.OrganizerProfile;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.AccountRepository;
import edu.sst.volunteershifthub.repository.OrganizerProfileRepository;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrganizerProfileService {
    private final OrganizerProfileRepository profiles;
    private final AccountRepository accounts;
    private final Clock clock;

    public OrganizerProfileService(OrganizerProfileRepository profiles, AccountRepository accounts, Clock clock) {
        this.profiles = profiles;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public OrganizerProfileResponse create(Caller caller, OrganizerProfileCreateRequest request) {
        caller.requireRole(Account.Role.ORGANIZER);
        if (profiles.findByAccount_Id(caller.accountId()).isPresent()) {
            throw ApiException.conflict("PROFILE_EXISTS", "This organizer already has a profile.");
        }
        String email = availableEmail(request.email(), null);
        Account account = accounts.getReferenceById(caller.accountId());
        OrganizerProfile profile = new OrganizerProfile(account, Input.text(request.organizationName(), "organizationName"),
                email, Input.text(request.mission(), "mission"), Input.tags(request.causeTags()), clock.instant());
        return response(profiles.save(profile));
    }

    public List<OrganizerProfileResponse> findAll() {
        return profiles.findAll(Sort.by("id")).stream().map(OrganizerProfileService::response).toList();
    }

    public OrganizerProfileResponse findById(long id) {
        return profiles.findById(id).map(OrganizerProfileService::response)
                .orElseThrow(() -> ApiException.missing("Organizer profile"));
    }

    @Transactional
    public OrganizerProfileResponse replace(Caller caller, long id, OrganizerProfileReplaceRequest request) {
        OrganizerProfile profile = lockOwned(caller, id);
        return update(profile, request.organizationName(), request.email(), request.mission(), request.causeTags());
    }

    @Transactional
    public OrganizerProfileResponse patch(Caller caller, long id, OrganizerProfilePatchRequest request) {
        OrganizerProfile profile = lockOwned(caller, id);
        return update(profile,
                request.organizationName() == null ? profile.getOrganizationName() : request.organizationName(),
                request.email() == null ? profile.getEmail() : request.email(),
                request.mission() == null ? profile.getMission() : request.mission(),
                request.causeTags() == null ? profile.getCauseTags() : request.causeTags());
    }

    public List<OrganizerProfileResponse> searchByTag(String tag) {
        return profiles.findDistinctByTag(Input.tag(tag)).stream().map(OrganizerProfileService::response).toList();
    }

    private OrganizerProfile lockOwned(Caller caller, long id) {
        caller.requireRole(Account.Role.ORGANIZER);
        OrganizerProfile profile = profiles.lockById(id).orElseThrow(() -> ApiException.missing("Organizer profile"));
        caller.requireOwner(profile.getAccount().getId());
        return profile;
    }

    private OrganizerProfileResponse update(OrganizerProfile profile, String name, String email,
                                             String mission, Collection<String> tags) {
        profile.replace(Input.text(name, "organizationName"), availableEmail(email, profile.getId()),
                Input.text(mission, "mission"), Input.tags(tags), clock.instant());
        return response(profile);
    }

    private String availableEmail(String email, Long profileId) {
        String normalized = Input.email(email);
        if (profiles.findByEmailIgnoreCase(normalized).filter(profile -> !profile.getId().equals(profileId)).isPresent()) {
            throw ApiException.conflict("EMAIL_IN_USE", "The contact email is already in use.");
        }
        return normalized;
    }

    private static OrganizerProfileResponse response(OrganizerProfile profile) {
        return new OrganizerProfileResponse(profile.getId(), profile.getAccount().getId(), profile.getOrganizationName(),
                profile.getEmail(), profile.getMission(), profile.getCauseTags().stream().sorted().toList(),
                profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
