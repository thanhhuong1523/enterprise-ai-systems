package com.vccorp.eap.repository;

import com.vccorp.eap.model.TaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<TaskEntity, String> {

    List<TaskEntity> findByStatusIn(Collection<String> statuses);

    List<TaskEntity> findByStatusInAndUpdatedAtBefore(Collection<String> statuses, Instant cutoff);
}
