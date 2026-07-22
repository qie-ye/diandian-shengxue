package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.TemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, Long> {

    List<TemplateVersion> findByTemplateIdOrderBySnapshotAtDesc(Long templateId);

    List<TemplateVersion> findByTemplateCodeOrderBySnapshotAtDesc(String templateCode);
}
