package edu.sst.volunteershifthub.repository;

import java.util.Optional;

import edu.sst.volunteershifthub.entity.Avatar;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvatarRepository extends JpaRepository<Avatar, Long> {
    Optional<Avatar> findByAccount_Id(long accountId);
}
