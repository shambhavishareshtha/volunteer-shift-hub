package edu.sst.volunteershifthub.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;

import edu.sst.volunteershifthub.config.AppProperties;
import edu.sst.volunteershifthub.dto.AvatarResponse;
import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.entity.Avatar;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.AccountRepository;
import edu.sst.volunteershifthub.repository.AvatarRepository;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.storage.FileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AvatarService {
    public static final String MEDIA_PATH = "/api/accounts/me/avatar";
    public record Media(String contentType, byte[] bytes) {}

    private static final Logger log = LoggerFactory.getLogger(AvatarService.class);
    private final AccountRepository accounts;
    private final AvatarRepository avatars;
    private final FileStorage storage;
    private final AppProperties properties;
    private final Clock clock;

    public AvatarService(AccountRepository accounts, AvatarRepository avatars, FileStorage storage,
                         AppProperties properties, Clock clock) {
        this.accounts = accounts;
        this.avatars = avatars;
        this.storage = storage;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AvatarResponse upload(Caller caller, MultipartFile file) {
        AvatarImage image = AvatarImage.validate(file, properties.maxAvatarBytes());
        Account account = lockAccount(caller);
        Avatar avatar = avatars.findByAccount_Id(caller.accountId()).orElseGet(() -> new Avatar(account));
        String previousKey = avatar.getStorageKey();
        String newKey;
        try {
            newKey = storage.write(image.bytes());
        } catch (IOException error) {
            if (error.getSuppressed().length > 0) {
                log.warn("Could not clean up a partially written avatar");
            }
            throw new UncheckedIOException(error);
        }
        cleanupOnCompletion(previousKey, newKey);
        avatar.replace(newKey, image.contentType(), image.bytes().length, clock.instant());
        avatars.save(avatar);
        return new AvatarResponse(MEDIA_PATH, avatar.getContentType(), avatar.getByteSize(), avatar.getUpdatedAt());
    }

    @Transactional
    public Media read(Caller caller) {
        // Hold a shared row lock until the file bytes have been read.
        accounts.lockForRead(caller.accountId()).orElseThrow(ApiException::unauthenticated);
        Avatar avatar = avatars.findByAccount_Id(caller.accountId()).orElseThrow(() -> ApiException.missing("Avatar"));
        try {
            return new Media(avatar.getContentType(), storage.read(avatar.getStorageKey(), avatar.getByteSize()));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @Transactional
    public void remove(Caller caller) {
        lockAccount(caller);
        avatars.findByAccount_Id(caller.accountId()).ifPresent(avatar -> {
            cleanupOnCompletion(avatar.getStorageKey(), null);
            avatars.delete(avatar);
        });
    }

    private Account lockAccount(Caller caller) {
        return accounts.lockForWrite(caller.accountId()).orElseThrow(ApiException::unauthenticated);
    }

    private void cleanupOnCompletion(String previousKey, String newKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    deleteSafely(previousKey);
                } else if (status == STATUS_ROLLED_BACK) {
                    deleteSafely(newKey);
                } else {
                    log.warn("Avatar transaction outcome is unknown. Retaining files for reconciliation.");
                }
            }
        });
    }

    private void deleteSafely(String key) {
        if (key == null) {
            return;
        }
        try {
            storage.delete(key);
        } catch (IOException | RuntimeException error) {
            log.warn("Could not clean up avatar file {}", key);
        }
    }
}
