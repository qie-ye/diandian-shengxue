package com.fkw.reportengine.audit;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ReportBizTracker")
class ReportBizTrackerTest {

    private static JdbcDataSource ds;
    private JdbcTemplate jdbcTemplate;
    private ReportBizTracker tracker;

    @BeforeAll
    static void initDb() {
        ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:biztracker;DB_CLOSE_DELAY=-1;MODE=MySQL");
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate = new JdbcTemplate(ds);
        jdbcTemplate.execute("DROP TABLE IF EXISTS t_biz_event");
        jdbcTemplate.execute("CREATE TABLE t_biz_event ("
                + "id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                + "event_type VARCHAR(20), "
                + "template_code VARCHAR(50), "
                + "event_time DATETIME, "
                + "event_data VARCHAR(2000))");

        insert(LocalDate.of(2026, 7, 21), "generate", "zhiyuan_E1");
        insert(LocalDate.of(2026, 7, 21), "generate", "zhiyuan_E1");
        insert(LocalDate.of(2026, 7, 21), "success", "zhiyuan_E1");
        insert(LocalDate.of(2026, 7, 21), "purchase", "zhiyuan_E1");
        insert(LocalDate.of(2026, 7, 21), "generate", "zhiyuan_E2");
        insert(LocalDate.of(2026, 7, 21), "success", "zhiyuan_E2");
        insert(LocalDate.of(2026, 7, 22), "generate", "zhiyuan_E1");
        insert(LocalDate.of(2026, 7, 22), "success", "zhiyuan_E1");

        tracker = new ReportBizTracker(jdbcTemplate);
    }

    private void insert(LocalDate date, String type, String templateCode) {
        jdbcTemplate.update(
            "INSERT INTO t_biz_event (event_type, template_code, event_time) VALUES (?, ?, ?)",
            type, templateCode, date.atStartOfDay());
    }

    @AfterAll
    static void tearDown() {
        if (ds != null) {
            var jt = new JdbcTemplate(ds);
            jt.execute("DROP TABLE IF EXISTS t_biz_event");
        }
    }

    @Test
    @DisplayName("转化漏斗计数")
    void shouldReturnFunnelData() {
        var funnel = tracker.getFunnel(
            LocalDate.of(2026, 7, 21), LocalDate.of(2026, 7, 21));

        assertEquals(4, funnel.getGenerates());
        assertEquals(3, funnel.getSuccesses());
        assertEquals(1, funnel.getPurchases());
    }

    @Test
    @DisplayName("空日期返回0")
    void shouldReturnZeroForEmptyRange() {
        var funnel = tracker.getFunnel(
            LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 1));
        assertEquals(0, funnel.getGenerates());
    }

    @Test
    @DisplayName("热门模板排序")
    void shouldReturnTopTemplates() {
        List<ReportBizTracker.TemplateRank> top = tracker.getTopTemplates(
            LocalDate.of(2026, 7, 21), LocalDate.of(2026, 7, 22), 10);

        assertFalse(top.isEmpty());
        assertEquals("zhiyuan_E1", top.get(0).getTemplateCode());
    }
}
