package edu.sst.volunteershifthub.repository;

import java.util.Optional;

import edu.sst.volunteershifthub.entity.Notification;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    @EntityGraph(attributePaths = "signup")
    Page<Notification> findByRecipient_Id(long recipientId, Pageable page);

    @EntityGraph(attributePaths = "signup")
    Page<Notification> findByRecipient_IdAndReadAtIsNull(long recipientId, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id and n.recipient.id = :recipientId")
    Optional<Notification> lockOwned(@Param("id") long id, @Param("recipientId") long recipientId);
}
