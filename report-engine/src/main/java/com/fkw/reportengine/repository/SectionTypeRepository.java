package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.SectionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SectionTypeRepository extends JpaRepository<SectionType, String> {
    List<SectionType> findByCategory(String category);
}
