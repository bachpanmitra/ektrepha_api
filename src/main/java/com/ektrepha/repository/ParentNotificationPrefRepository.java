package com.ektrepha.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.ParentNotificationPref;

public interface ParentNotificationPrefRepository extends JpaRepository<ParentNotificationPref, Long> {

	Optional<ParentNotificationPref> findByParent_Id(Long parentId);

}
