package com.fkw.reportengine.atb;

/**
 * context 数据契约（轨2 生产层地基 — context 强校验，拍板 Q4）。
 *
 * <p>定义渲染 context（前端快照 + 编排注入）的 JSON Schema，供
 * {@link ComponentTreeValidator} 对 dataSource.type=context 的 path 做强校验
 * （不可解析 = HARD，拒绝保存）。
 *
 * <p>字段来源（ReportGenerationService context 构建 + prompt 定义）：
 * <ul>
 *   <li>顶层：studentId / userId / level / province / subjectType / batch / schoolName /
 *       subjectCombination / gkInfoId / reportTitle / student / scores / sxpg / xkpt /
 *       interest / dysx / profile / xqzd</li>
 *   <li>student：档案对象（name/highSchoolName/className/grade/exam/score/totalScore/rank/province/provinceRule）</li>
 *   <li>scores：嵌套数组 [{examName, scores:[{subjectName,score,full,rate,tier,segment,classRank,schoolRank}]}]</li>
 * </ul>
 */
public final class ContextContract {

    /** context 契约（JSON Schema）；字段为保守集合——现有模板仅绑定 context.student，扩张时同步扩充 */
    public static final String SCHEMA = """
            {
              "type": "object",
              "properties": {
                "studentId": {"type": "number"},
                "userId": {"type": "number"},
                "level": {"type": "string"},
                "province": {"type": "string"},
                "subjectType": {"type": "string"},
                "batch": {"type": "string"},
                "schoolName": {"type": "string"},
                "subjectCombination": {"type": "string"},
                "gkInfoId": {"type": "number"},
                "reportTitle": {"type": "string"},
                "student": {"type": "object", "properties": {
                    "name": {"type": "string"},
                    "highSchoolName": {"type": "string"},
                    "className": {"type": "string"},
                    "grade": {"type": "string"},
                    "exam": {"type": "string"},
                    "score": {"type": "number"},
                    "totalScore": {"type": "number"},
                    "rank": {"type": "number"},
                    "province": {"type": "string"},
                    "provinceRule": {"type": "object", "properties": {
                        "aspirationType": {"type": "string"},
                        "aspirationNum": {"type": "number"},
                        "batch": {"type": "string"}
                    }}
                }},
                "scores": {"type": "array", "items": {"type": "object", "properties": {
                    "examName": {"type": "string"},
                    "scores": {"type": "array", "items": {"type": "object", "properties": {
                        "subjectName": {"type": "string"},
                        "score": {"type": "number"},
                        "full": {"type": "number"},
                        "rate": {"type": "number"},
                        "tier": {"type": "string"},
                        "segment": {"type": "string"},
                        "classRank": {"type": "number"},
                        "schoolRank": {"type": "number"}
                    }}}
                }}},
                "sxpg": {"type": "object"},
                "xkpt": {"type": "object"},
                "interest": {"type": "object"},
                "dysx": {"type": "object"},
                "profile": {"type": "object"},
                "xqzd": {"type": "object"}
              }
            }
            """;

    private ContextContract() {}
}
