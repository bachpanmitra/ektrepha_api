package com.ektrepha.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.ParentConsent;
import com.ektrepha.model.ParentConsentPurpose;

public interface ParentConsentRepository extends JpaRepository<ParentConsent, Long> {

	List<ParentConsent> findByParent_Id(Long parentId);

	Optional<ParentConsent> findByParent_IdAndPurpose(Long parentId, ParentConsentPurpose purpose);

}
