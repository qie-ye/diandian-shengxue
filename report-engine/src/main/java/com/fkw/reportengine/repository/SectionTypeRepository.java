package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.SectionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Section类型预定义数据访问层
 *
 * 对应表: t_section_type
 * 预定义6种类型: ai_advice/ai_analysis/ai_policy/data_table/static_header/static_footer
 */
@Repository
public interface SectionTypeRepository extends JpaRepository<SectionType, String> {

    /**
     * 按分类查询Section类型
     *
     * @param category 分类（AI/DATA/STATIC）
     * @return 该分类下的所有Section类型
     */
    List<SectionType> findByCategory(String category);
}
