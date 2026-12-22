package edu.sst.volunteershifthub.controller;

import edu.sst.volunteershifthub.dto.AvatarResponse;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.AvatarService;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(AvatarService.MEDIA_PATH)
public class AvatarController {
    private final AvatarService avatars;

    public AvatarController(AvatarService avatars) {
        this.avatars = avatars;
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AvatarResponse upload(@AuthenticationPrincipal Jwt principal, @RequestPart("file") MultipartFile file) {
        return avatars.upload(Caller.from(principal), file);
    }

    @GetMapping(produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE})
    public ResponseEntity<byte[]> read(@AuthenticationPrincipal Jwt principal) {
        AvatarService.Media media = avatars.read(Caller.from(principal));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(media.contentType()))
                .cacheControl(CacheControl.noStore()).body(media.bytes());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt principal) {
        avatars.remove(Caller.from(principal));
    }
}
