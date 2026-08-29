package com.fkw.reportengine.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 报告 PDF print 覆盖层注入器（收敛旧域移动端模板 HTML↔PDF 展示差距）。
 *
 * <p>背景：用户端报告 PDF 统一由 {@link PdfGenerator}（OpenHTMLToPDF）以 print 媒体渲染。
 * OpenHTMLToPDF 不认 CSS var()/grid（flex 仅部分支持），而移动端 D1 报告模板
 * （V65 起挂到升学评估 shengxue_G1）大量使用 {@code :root} 变量 + flex/grid +
 * fixed/sticky + 渐变，导致 HTML 预览与 PDF 差距大。
 *
 * <p>本类与 {@code AtbPdfExporter.ATB_PDF_CSS} 同一思路：在 PDF 渲染前注入一段
 * {@code @media print} 覆盖 CSS ——
 * <ol>
 *   <li>色值展开：把 var(--*) 引用展开为具体值（openhtmltopdf 不认 var()，颜色会丢）；</li>
 *   <li>布局兜底：flex/grid → block / table / float，规避塌陷错位；</li>
 *   <li>Web UI 隐藏 + 交互静态化：top-nav/hero-bg 隐藏、Collapse 展开、动画关闭；</li>
 *   <li>分页优化：@page A4、跨页重复表头、卡片防拆。</li>
 * </ol>
 *
 * <p>OpenHTMLToPDF 以 print 媒体渲染（@media screen 整块跳过），故对 Web 预览（screen）零影响；
 * 注入仅作用于 PDF 路径的 HTML 副本，不改动入库/展示的 ctx.html。
 * 模板自带 @page（如志愿 E1 定制边距）时保留其规则，仅缺省时补 A4。
 *
 * <p>幂等：含标记则跳过；无 {@code </head>} 时降级到 {@code </body>} 前 / 文档末尾。
 */
@Slf4j
@Component
public class ReportPrintCssInjector {

    /** 幂等标记 */
    private static final String MARKER = "/* REPORT_PRINT_CSS */";

    /** 缺省 A4 页面规则（模板自带 @page 时移除，避免覆盖其定制边距） */
    private static final String PAGE_RULE = "@page { size: A4; margin: 16mm 14mm; }";

    /** @media print 覆盖层主体 */
    private static final String PRINT_MEDIA_CSS = """
            @media print {
              /* ---- 1. 通用约定（no-print / print-only / print-keep / print-break-*） ---- */
              .no-print{display:none !important;}
              .print-only{display:block !important;}
              .print-keep{page-break-inside:avoid;break-inside:avoid;}
              .print-break-before{page-break-before:always;break-before:page;}
              .print-break-after{page-break-after:always;break-after:page;}
              *,*::before,*::after{animation:none !important;transition:none !important;}
              .animate{opacity:1 !important;transform:none !important;}

              /* ---- 2. Web UI 隐藏 + 交互静态化（移动端 D1 报告） ---- */
              .top-nav{display:none !important;}
              /* hero-bg 渐变/点阵 openhtmltopdf 不支持，改用 solid 浅色块保留顶部视觉重量 */
              .hero-bg{display:block !important;position:relative !important;top:auto !important;left:auto !important;transform:none !important;width:100% !important;max-width:480px !important;margin:0 auto;height:200px !important;background:#EFF6FF !important;}
              .hero-bg::after{display:none !important;}
              body{padding-bottom:0 !important;}
              /* section-label 用 block 避免 inline-block 在 openhtmltopdf 下 CJK 换行 */
              .section-label{display:block !important;color:#2563EB !important;}
              .section-label .dot{background:#2563EB !important;}
              .section-desc{color:#64748B !important;}
              .collapse-body{display:block !important;max-height:none !important;height:auto !important;overflow:visible !important;}
              /* V107 折叠组件 details 化：openhtmltopdf 不识别 details/summary，块级化保证内容可见 */
              details.collapse,summary.collapse-header,.collapse-body{display:block !important;}
              .collapse-header{cursor:default;}
              .collapse-header svg{display:none !important;}

              /* ---- 3. 色值展开（openhtmltopdf 不认 var()，颜色/圆角/阴影补齐） ---- */
              body{background:#F8FAFC !important;color:#1F2937 !important;}
              /* 学生卡片：用 table 布局替代 flex，保证标签-值对齐 */
              .student-card{background:#fff !important;border:1px solid #E2E8F0 !important;border-radius:12px !important;display:block !important;}
              .student-row{display:table !important;width:100% !important;border-collapse:collapse !important;margin-bottom:0 !important;}
              .student-row span{display:table-cell !important;vertical-align:middle !important;}
              .student-row span:first-child{width:30% !important;color:#64748B !important;padding:8px 12px !important;}
              .student-row span:last-child{width:70% !important;text-align:right !important;font-weight:600 !important;padding:8px 12px !important;}
              .text-sub{color:#64748B !important;}
              .text-muted{color:#94A3B8 !important;}
              .card{background:#fff !important;border:1px solid #E2E8F0 !important;border-radius:16px !important;}
              .card-sub{color:#64748B !important;}
              .tag{display:inline-block !important;}
              .tag-info{background:#EFF6FF !important;color:#1D4ED8 !important;}
              .tag-success{background:#ECFDF5 !important;color:#047857 !important;}
              .tag-warning{background:#FFFBEB !important;color:#B45309 !important;}
              .tag-danger{background:#FEF2F2 !important;color:#B91C1C !important;}
              .section-label{display:block !important;color:#2563EB !important;}
              .section-label .dot{background:#2563EB !important;}
              .section-desc{color:#64748B !important;}
              .hero-badge{display:inline-block !important;background:#fff !important;border:1px solid #E2E8F0 !important;color:#64748B !important;border-radius:999px !important;}
              .student-card{background:#fff !important;border:1px solid #E2E8F0 !important;border-radius:12px !important;display:block !important;}
              .student-row{border-bottom:1px dashed #E2E8F0 !important;}
              .student-row span:first-child{color:#64748B !important;}
              .summary-box{background:#EFF6FF !important;border:1px solid #BFDBFE !important;border-radius:12px !important;color:#1E3A8A !important;}
              .insight-item{background:#fff !important;border:1px solid #E2E8F0 !important;border-radius:12px !important;margin-bottom:12px !important;padding:16px !important;}
              .insight-icon.success{background:#ECFDF5 !important;color:#10B981 !important;}
              .insight-icon.warning{background:#FFFBEB !important;color:#F59E0B !important;}
              .insight-icon.danger{background:#FEF2F2 !important;color:#EF4444 !important;}
              .insight-icon.info{background:#EFF6FF !important;color:#3B82F6 !important;}
              .insight-label{color:#64748B !important;}
              .data-table th{background:#F1F5F9 !important;color:#64748B !important;}
              .data-table th,.data-table td{border-bottom:1px solid #E2E8F0 !important;}
              .seg-score{color:#64748B !important;}
              .chart-wrap{background:#FAFBFD !important;border:1px solid #E2E8F0 !important;border-radius:12px !important;}
              .chart-cap{display:block !important;text-align:center !important;color:#64748B !important;}
              .so-what{background:#EFF6FF !important;border-left:3px solid #3B82F6 !important;color:#2C4A7A !important;}
              .pyramid-level{border:1px solid #E2E8F0 !important;background:#fff !important;border-radius:12px !important;}
              .pyramid-level.target{border-color:#2563EB !important;background:#EFF6FF !important;}
              .pyramid-level.current{border-color:#10B981 !important;background:#ECFDF5 !important;}
              .pyramid-level.safe{border-color:#D1D5DB !important;background:#F9FAFB !important;}
              .pyramid-badge{background:#F1F5F9 !important;color:#64748B !important;}
              .pyramid-level.target .pyramid-badge{background:#2563EB !important;color:#fff !important;}
              .pyramid-level.current .pyramid-badge{background:#10B981 !important;color:#fff !important;}
              .pyramid-school{color:#64748B !important;}
              .pyramid-job{color:#94A3B8 !important;}
              .pyramid-mark.target{background:#2563EB !important;color:#fff !important;}
              .pyramid-mark.current{background:#10B981 !important;color:#fff !important;}
              .pyramid-mark.safe{background:#E5E7EB !important;color:#4B5563 !important;}
              .collapse{border:1px solid #E2E8F0 !important;border-radius:12px !important;}
              .collapse-header{background:#fff !important;color:#1F2937 !important;}
              .collapse-body{background:#fff !important;}
              .action-card{border-left:4px solid #2563EB !important;}
              .action-card .who-when{color:#94A3B8 !important;}
              .action-card li{color:#1F2937 !important;}
              .habit-card{border-left:4px solid #F59E0B !important;background:#FFFBEB !important;}
              .week-table th,.week-table td{border:1px solid #E2E8F0 !important;}
              .week-table th{background:#F1F5F9 !important;color:#64748B !important;}
              .next-card{background:#fff !important;border:1px solid #E2E8F0 !important;border-radius:12px !important;}
              .next-icon{background:#EFF6FF !important;color:#2563EB !important;}
              .next-price{color:#2563EB !important;}
              .next-desc{color:#64748B !important;}
              .footer-note{color:#9CA3AF !important;}

              /* ---- 4. 布局兜底（flex/grid → block/table/float，规避 openhtmltopdf flex 塌陷） ---- */
              .card-header{display:block !important;overflow:hidden !important;}
              .card-header .tag{float:right !important;}
              /* 学生卡片已在 section 3 用 table 布局处理，此处不再重复 */
              .insight-list{display:block !important;}
              .insight-item{display:block !important;overflow:hidden !important;padding:16px !important;margin-bottom:12px !important;}
              .insight-icon{display:block !important;float:left !important;margin:0 12px 0 0 !important;width:32px !important;height:32px !important;text-align:center !important;line-height:32px !important;border-radius:50% !important;}
              .insight-body{display:block !important;overflow:hidden !important;}
              .seg-row{display:block !important;overflow:hidden !important;padding:6px 0 !important;}
              .seg-name{display:block !important;float:left !important;width:44px !important;}
              .seg-score{display:block !important;float:left !important;width:64px !important;text-align:left !important;}
              .seg-track{display:table !important;table-layout:fixed !important;width:100% !important;border-collapse:collapse !important;margin:2px 0 !important;}
              .seg-cell{display:table-cell !important;height:22px !important;text-align:center !important;vertical-align:middle !important;}
              .seg-tag{display:block !important;float:right !important;width:30px !important;}
              .pyramid{display:block !important;}
              .pyramid-level{display:block !important;overflow:hidden !important;padding:10px 12px !important;margin-bottom:8px !important;}
              .pyramid-badge{display:block !important;float:left !important;margin-right:12px !important;width:44px !important;height:44px !important;text-align:center !important;line-height:44px !important;border-radius:50% !important;}
              .pyramid-text{display:block !important;overflow:hidden !important;}
              .pyramid-mark{float:right !important;}
              .next-card{display:block !important;overflow:hidden !important;}
              .next-icon{display:block !important;float:left !important;margin-right:12px !important;width:40px !important;height:40px !important;text-align:center !important;line-height:40px !important;border-radius:10px !important;}
              .next-card > div:last-child{display:block !important;overflow:hidden !important;}

              /* ---- 5. 分页优化（章节/卡片/表格） ---- */
              thead{display:table-header-group;}
              tr{page-break-inside:avoid;break-inside:avoid;}
              .card-title,.section-title{page-break-after:avoid;break-after:avoid;}
              .student-card,.summary-box,.seg-chart,.chart-wrap,.so-what,.pyramid-level,.next-card{page-break-inside:avoid;break-inside:avoid;}
            }
            """;

    private static final String PRINT_CSS =
        "<style>\n" + MARKER + "\n" + PAGE_RULE + "\n" + PRINT_MEDIA_CSS + "</style>\n";

    /**
     * 向 PDF 渲染用 HTML 注入 print 覆盖层（幂等）。
     *
     * @param html 已渲染的完整 HTML（FreeMarker 输出）
     * @return 注入后的 HTML；含标记或输入为空时原样返回
     */
    public String inject(String html) {
        if (html == null || html.isEmpty() || html.contains(MARKER)) {
            return html;
        }
        String css = PRINT_CSS;
        // 模板自带 @page（如志愿 E1 定制边距）时移除本层 @page，避免覆盖其规则
        if (html.contains("@page")) {
            css = css.replace(PAGE_RULE, "");
        }
        int headEnd = html.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + css + html.substring(headEnd);
        }
        int bodyEnd = html.indexOf("</body>");
        if (bodyEnd >= 0) {
            return html.substring(0, bodyEnd) + css + html.substring(bodyEnd);
        }
        return html + css;
    }
}
