package edu.sst.volunteershifthub.controller;

import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.dto.SignupResponse;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.SignupService;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SignupController {
    private final SignupService signups;

    public SignupController(SignupService signups) {
        this.signups = signups;
    }

    @PostMapping("/listings/{shiftId}/signups")
    @ResponseStatus(HttpStatus.CREATED)
    public SignupResponse signup(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long shiftId) {
        return signups.signup(Caller.from(principal), shiftId);
    }

    @PostMapping("/listings/{shiftId}/signups/{id}/cancel")
    public SignupResponse cancel(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long shiftId,
                                 @PathVariable @Positive long id) {
        return signups.cancel(Caller.from(principal), shiftId, id);
    }

    @GetMapping("/listings/{shiftId}/roster")
    public PageResponse<SignupResponse> roster(@AuthenticationPrincipal Jwt principal,
            @PathVariable @Positive long shiftId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return signups.roster(Caller.from(principal), shiftId, page, size);
    }

    @GetMapping("/signups/mine")
    public PageResponse<SignupResponse> mine(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "false") boolean upcoming, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return signups.mine(Caller.from(principal), upcoming, page, size);
    }
}
