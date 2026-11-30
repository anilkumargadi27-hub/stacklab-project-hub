package com.stacklab.projecthub.repository;

import com.stacklab.projecthub.domain.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @EntityGraph(attributePaths = {"recipient"})
    Page<Notification> findByRecipientId(Long recipientId, Pageable pageable);

    @EntityGraph(attributePaths = {"recipient"})
    Page<Notification> findByRecipientIdAndRead(Long recipientId, boolean read, Pageable pageable);

    @EntityGraph(attributePaths = {"recipient"})
    Optional<Notification> findWithRecipientById(Long id);

    long countByRecipientIdAndReadFalse(Long recipientId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Notification n SET n.read = true, n.readAt = :now WHERE n.recipient.id = :recipientId AND n.read = false")
    int markAllReadByRecipientId(@Param("recipientId") Long recipientId, @Param("now") Instant now);
}
