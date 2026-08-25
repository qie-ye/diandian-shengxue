package com.fkw.appservice.controller;

import com.fkw.appservice.client.ReportEngineClient;
import com.fkw.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/app-api/report")
@RequiredArgsConstructor
public class ReportWxController {

    private final ReportEngineClient reportEngineClient;

    @PostMapping("/submit")
    public Mono<ApiResponse<Map>> submitGenerate(@Valid @RequestBody GenerateReq req) {
        log.info("[ReportWx] 提交生成: templateCode={}, studentId={}", req.getTemplateCode(), req.getStudentId());
        ReportEngineClient.GenerateRequest engineReq = new ReportEngineClient.GenerateRequest();
        engineReq.setTemplateCode(req.getTemplateCode());
        engineReq.setStudentId(req.getStudentId());
        engineReq.setUserId(req.getUserId());
        engineReq.setLevel(req.getLevel());
        engineReq.setProvince(req.getProvince());
        engineReq.setSubjectType(req.getSubjectType());
        engineReq.setBatch(req.getBatch());
        engineReq.setSchoolName(req.getSchoolName());
        engineReq.setSubjectCombination(req.getSubjectCombination());
        engineReq.setReportTitle(req.getReportTitle());
        engineReq.setStudent(req.getStudent());
        engineReq.setSxpg(req.getSxpg());
        engineReq.setScores(req.getScores());
        engineReq.setXkpt(req.getXkpt());
        engineReq.setInterest(req.getInterest());
        engineReq.setDysx(req.getDysx());
        engineReq.setProfile(req.getProfile());
        engineReq.setXqzd(req.getXqzd());
        return reportEngineClient.submitGenerate(engineReq);
    }

    @GetMapping("/status/{taskId}")
    public Mono<ApiResponse<Map>> queryStatus(@PathVariable String taskId) {
        return reportEngineClient.queryStatus(taskId);
    }

    @GetMapping("/progress/{taskId}")
    public Mono<ApiResponse<Map>> queryProgress(@PathVariable String taskId) {
        return reportEngineClient.queryProgress(taskId);
    }

    @GetMapping("/download/url/{fileId}")
    public Mono<ApiResponse<String>> getPdfUrl(@PathVariable String fileId) {
        return reportEngineClient.getPdfUrl(fileId);
    }

    @GetMapping("/download/{taskId}")
    public Mono<ResponseEntity<byte[]>> downloadPdf(@PathVariable String taskId) {
        return reportEngineClient.downloadPdf(taskId)
            .map(bytes -> ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "inline; filename=\"report.pdf\"")
                .body(bytes))
            .onErrorResume(e -> Mono.just(
                ResponseEntity.status(404).build()));
    }

    @GetMapping(value = "/html/{taskId}", produces = {MediaType.TEXT_HTML_VALUE, MediaType.APPLICATION_JSON_VALUE, "text/html;charset=UTF-8"})
    public Mono<ResponseEntity<String>> getHtml(@PathVariable String taskId) {
        return reportEngineClient.getHtml(taskId)
            .map(html -> ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.valueOf("text/html;charset=UTF-8"))
                .body(html))
            .onErrorResume(e -> Mono.just(
                ResponseEntity.status(404).body("报告未生成或不存在")));
    }

    @PostMapping("/rate")
    public Mono<ApiResponse<Void>> submitRating(@Valid @RequestBody RateReq req) {
        return reportEngineClient.submitRating(req.getTaskId(), req.getRating());
    }

    @GetMapping("/price/{typeCode}")
    public Mono<ApiResponse<Map>> getPricing(@PathVariable String typeCode) {
        return reportEngineClient.getPricing(typeCode);
    }

    @GetMapping("/history")
    public Mono<ApiResponse<List>> listReports(@RequestParam Long studentId,
            @RequestParam(required = false) String moduleCode) {
        return reportEngineClient.listReports(studentId, moduleCode);
    }

    /** 按报告读取其生成时刻的志愿表快照（历史报告"查看对应志愿表"） */
    @GetMapping("/{taskId}/aspirations")
    public Mono<ApiResponse<Map>> getAspirations(@PathVariable String taskId) {
        return reportEngineClient.getAspirations(taskId);
    }

    @PostMapping("/submit-batch")
    public Mono<ApiResponse<List>> generateBatch(@Valid @RequestBody BatchGenerateReq req) {
        log.info("[ReportWx] 批量生成: templateCode={}, count={}", req.getTemplateCode(), req.getStudentIds().size());
        ReportEngineClient.BatchGenerateRequest engineReq = new ReportEngineClient.BatchGenerateRequest();
        engineReq.setTemplateCode(req.getTemplateCode());
        engineReq.setStudentIds(req.getStudentIds());
        engineReq.setUserId(req.getUserId());
        engineReq.setLevel(req.getLevel());
        engineReq.setProvince(req.getProvince());
        engineReq.setSubjectType(req.getSubjectType());
        engineReq.setBatch(req.getBatch());
        engineReq.setSchoolName(req.getSchoolName());
        engineReq.setSubjectCombination(req.getSubjectCombination());
        engineReq.setGkInfoId(req.getGkInfoId());
        return reportEngineClient.generateBatch(engineReq);
    }

    @Data
    public static class GenerateReq {
        @NotBlank
        private String templateCode;
        @NotNull
        private Long studentId;
        @NotNull
        private Long userId;
        private Long gkInfoId;
        @Min(1)
        private Integer level = 1;
        private String province;
        private String subjectType;
        private String batch;
        /** 高中学校名称 */
        private String schoolName;
        /** 选科组合，如"物理+化学+生物" */
        private String subjectCombination;
        /** 报告名称（生成时固化，前端生成时传入） */
        private String reportTitle;
        /** 学生档案快照（前端传入） */
        private Map<String, Object> student;
        /** 升学评估定位结果快照（前端传入，可选） */
        private Map<String, Object> sxpg;
        /** 成绩快照列表（前端传入，可选） */
        private List<Map<String, Object>> scores;
        /** 选科沙盘预测结果快照（前端传入，可选） */
        private Map<String, Object> xkpt;
        /** 兴趣/职业/测评快照（前端传入，可选） */
        private Map<String, Object> interest;
        /** 多元升学预测结果快照（前端传入，可选） */
        private Map<String, Object> dysx;
        /** 多元升学个人画像快照（前端传入，可选） */
        private Map<String, Object> profile;
        /** 学情诊断预测结果快照（前端传入，未做诊断可不传） */
        private Map<String, Object> xqzd;
    }

    @Data
    public static class RateReq {
        @NotBlank
        private String taskId;
        @Min(1)
        private Integer rating;
    }

    @Data
    public static class BatchGenerateReq {
        @NotBlank
        private String templateCode;
        @NotNull
        @jakarta.validation.constraints.Size(min = 1, max = 100)
        private List<Long> studentIds;
        @NotNull
        private Long userId;
        @Min(1)
        private Integer level = 1;
        private String province;
        private String subjectType;
        private String batch;
        private String schoolName;
        private String subjectCombination;
        private Long gkInfoId;
    }
}
