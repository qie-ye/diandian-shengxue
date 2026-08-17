/**
 * 模板块定义（迁移自 `static/editor/editor-blocks.js`）。
 * 数据语义原样搬（TS 化 + 类型），本阶段不做模板块体系重构。
 *
 * 结构：`content` 为 GrapesJS 组件树（tagName/classes/attributes/style/components），
 * `freemarker` 为对应的 FreeMarker 源码（渲染时使用），`dataSource` 为数据源配置。
 */

/** 数据源配置 */
export interface BlockDataSource {
  type: string
  model?: string
  dataView?: string
  function?: string
  resultKey?: string
}

/** 模板块定义 */
export interface EditorBlock {
  id: string
  label: string
  hint: string
  category: string
  typeCode?: string
  icon?: string
  media?: string
  content: Record<string, unknown>
  /** 对应的 FreeMarker 源码（渲染时使用；基础布局块无此字段） */
  freemarker?: string
  /** 数据源配置（基础布局块无此字段） */
  dataSource?: BlockDataSource | null
}

export const SECTION_BLOCKS: EditorBlock[] = [
  {
    "id": "dd-e1-header",
    "label": "报告页头",
    "hint": "深蓝顶栏：标题/分数/科目/AI状态徽章",
    "category": "E1·结构",
    "typeCode": "e1_header",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"2\" y=\"4\" width=\"20\" height=\"5\" rx=\"2\" fill=\"#1f3d7a\"/><rect x=\"4\" y=\"11\" width=\"12\" height=\"2\" rx=\"1\" fill=\"#b9c8e8\"/><rect x=\"4\" y=\"15\" width=\"8\" height=\"2\" rx=\"1\" fill=\"#b9c8e8\"/></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "report-header"
      ],
      "attributes": {
        "data-section-type": "e1_header"
      },
      "style": {
        "background": "#1f3d7a",
        "border-radius": "10px",
        "padding": "20px 24px",
        "position": "relative",
        "color": "#ffffff",
        "margin-bottom": "20px"
      },
      "components": [
        {
          "tagName": "div",
          "classes": [
            "rh-title"
          ],
          "components": "${reportTitle!\"高考志愿填报分析报告\"}",
          "style": {
            "font-size": "20px",
            "font-weight": "bold",
            "color": "#ffffff",
            "letter-spacing": "2px"
          }
        },
        {
          "tagName": "div",
          "classes": [
            "rh-sub"
          ],
          "components": "点点升学 · 智能志愿诊断引擎 | ${province!\"广东\"} · ${subjectCombination!\"物化生\"} | ${student.score!\"600\"}分 · 全省${student.rank!\"25000\"}名",
          "style": {
            "color": "#b9c8e8",
            "font-size": "11px",
            "margin-top": "6px",
            "letter-spacing": "1px"
          }
        },
        {
          "tagName": "div",
          "classes": [
            "rh-badge",
            "badge-ok"
          ],
          "components": "结构合理",
          "style": {
            "position": "absolute",
            "right": "20px",
            "top": "20px",
            "padding": "3px 14px",
            "border-radius": "14px",
            "font-size": "12px",
            "font-weight": "bold",
            "background": "#22c55e",
            "color": "#fff"
          }
        }
      ]
    },
    "freemarker": "<div class=\"report-header\">\n  <div class=\"rh-title\">${reportTitle!\"高考志愿填报分析报告\"}</div>\n  <div class=\"rh-sub\">点点升学 · 智能志愿诊断引擎 | ${province!\"-\"} · ${subjectCombination!\"-\"} | ${student.score!\"-\"}分 · 全省${student.rank!\"-\"}名</div>\n  <#if ai?? && ai.meta??>\n    <#if ai.meta.overall == \"ALL_FAILED\" || ai.meta.rationality == \"FALLBACK\">\n      <div class=\"rh-badge badge-pending\">待人工复核</div>\n    <#else>\n      <#assign evalText = (ai.overallEvaluation!\"\") + ((ai.conclusionAdvice.overallSummary)!\"\")>\n      <#assign isRisk = evalText?matches(\".*(风险|不合理|危险|严重|问题).*\")>\n      <div class=\"rh-badge ${isRisk?then(\"badge-risk\",\"badge-ok\")}\">${isRisk?then(\"存在风险\",\"结构合理\")}</div>\n    </#if>\n  <#else>\n    <div class=\"rh-badge badge-pending\">数据速览</div>\n  </#if>\n</div>",
    "dataSource": {
      "type": "BUILTIN",
      "function": "getStudentInfo",
      "resultKey": "student"
    }
  },
  {
    "id": "dd-e1-card1",
    "label": "卡1·合理性解读",
    "hint": "AI 总体评价文字",
    "category": "E1·合理性",
    "typeCode": "e1_rationality_text",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#eff6ff\" stroke=\"#2563eb\"/><text x=\"7\" y=\"16\" font-size=\"10\" fill=\"#2563eb\">文</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_rationality_text"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "文"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "1. 填报合理性解读"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "总体评估"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card",
            "text-justify"
          ],
          "components": "${ai.overallEvaluation!\"AI 分析中...\"}",
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff",
            "text-align": "justify"
          }
        }
      ]
    },
    "freemarker": "<#if hasRationality>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">文</div></td>\n    <td class=\"sec-name\">1. 填报合理性解读</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">总体评估</span></td>\n  </tr></table>\n  <div class=\"card text-justify\">${ai.overallEvaluation!\"\"}</div>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_rationality",
      "resultKey": "ai.overallEvaluation"
    }
  },
  {
    "id": "dd-e1-card2",
    "label": "卡2·6项检查",
    "hint": "6项合理性逐条核查（选科/梯度/保底/调剂/聚焦度/地域）",
    "category": "E1·合理性",
    "typeCode": "e1_rationality_check",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#f0fdf4\" stroke=\"#22c55e\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#22c55e\">✓</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_rationality_check"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "✓"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "2. 填报合理性 6 条"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "逐项核查"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "选科匹配：${ai.rationalityCheck.subjectMatch!\"-\"}"
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "梯度合理性：${ai.rationalityCheck.tierReasonable!\"-\"}"
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "保底志愿：${ai.rationalityCheck.lackSafeVolunteer!\"-\"}"
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "服从调剂：${ai.rationalityCheck.noAdjustmentSelected!\"-\"}"
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "专业聚焦度：${ai.rationalityCheck.majorFocused!\"-\"}"
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "check-item"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "span",
                  "classes": [
                    "check-icon",
                    "ci-ok"
                  ],
                  "components": "√",
                  "style": {
                    "display": "inline-block",
                    "width": "22px",
                    "height": "22px",
                    "border-radius": "11px",
                    "background": "#22c55e",
                    "color": "#fff",
                    "text-align": "center",
                    "line-height": "22px",
                    "font-size": "12px",
                    "font-weight": "bold",
                    "margin-right": "8px"
                  }
                },
                {
                  "tagName": "span",
                  "classes": [
                    "check-head"
                  ],
                  "components": "地域分布：${ai.rationalityCheck.tooConcentratedRegion!\"-\"}"
                }
              ]
            }
          ]
        }
      ]
    },
    "freemarker": "<#if ai.rationalityCheck??>\n<#assign rc = ai.rationalityCheck>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">✓</div></td>\n    <td class=\"sec-name\">2. 填报合理性 6 条</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">逐项核查</span></td>\n  </tr></table>\n  <#macro checkRow ok text>\n    <div class=\"check-item\">\n      <table class=\"check-table\"><tr>\n        <td style=\"width:22px;\"><div class=\"check-icon ${ok?then(\"ci-ok\",\"ci-risk\")}\">${ok?then(\"√\",\"×\")}</div></td>\n        <td class=\"check-head\">${text}</td>\n      </tr></table>\n    </div>\n  </#macro>\n  <#if rc.subjectMatch??><@checkRow ok=isOk(\"匹配\",rc.subjectMatch) text=rc.subjectMatch/></#if>\n  <#if rc.tierReasonable??><@checkRow ok=isOk(\"合理\",rc.tierReasonable) text=rc.tierReasonable/></#if>\n  <#if rc.lackSafeVolunteer??><@checkRow ok=isOk(\"安全\",rc.lackSafeVolunteer) text=rc.lackSafeVolunteer/></#if>\n  <#if rc.noAdjustmentSelected??><@checkRow ok=isOk(\"已勾选\",rc.noAdjustmentSelected) text=rc.noAdjustmentSelected/></#if>\n  <#if rc.majorFocused??><@checkRow ok=isOk(\"聚焦\",rc.majorFocused) text=rc.majorFocused/></#if>\n  <#if rc.tooConcentratedRegion??><@checkRow ok=isOk(\"分散\",rc.tooConcentratedRegion) text=rc.tooConcentratedRegion/></#if>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_rationality",
      "resultKey": "ai.rationalityCheck"
    }
  },
  {
    "id": "dd-e1-card3",
    "label": "卡3·位次解读",
    "hint": "总分位次 + AI 水平评估",
    "category": "E1·合理性",
    "typeCode": "e1_score_rank",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#eff6ff\" stroke=\"#2563eb\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#2563eb\">名</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_score_rank"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "名"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "3. 成绩位次解读"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "位次分析"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card",
            "text-justify"
          ],
          "components": "考生本省高考总分为 <span class=\"hl-blue\" style=\"color:#2563eb;font-weight:bold;\">${student.score!\"600\"} 分</span>，全省排位为 <span class=\"hl-blue\" style=\"color:#2563eb;font-weight:bold;\">${student.rank!\"25000\"}</span> 名。<br/>${ai.scoreRankAnalysis.levelEvaluation!\"\"}",
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff",
            "text-align": "justify"
          }
        }
      ]
    },
    "freemarker": "<#if ai.scoreRankAnalysis??>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">名</div></td>\n    <td class=\"sec-name\">3. 成绩位次解读</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">位次分析</span></td>\n  </tr></table>\n  <div class=\"card text-justify\">\n    考生本省高考总分为 <span class=\"hl-blue\">${tScore} 分</span>，全省排位为 <span class=\"hl-blue\">${rnk}</span> 名。<br/>\n    ${ai.scoreRankAnalysis.levelEvaluation!\"\"}\n  </div>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_rationality",
      "resultKey": "ai.scoreRankAnalysis"
    }
  },
  {
    "id": "dd-e1-card4",
    "label": "卡4·批次解读",
    "hint": "批次规则 + 本省填报提示",
    "category": "E1·合理性",
    "typeCode": "e1_batch_info",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#eff6ff\" stroke=\"#2563eb\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#2563eb\">批</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_batch_info"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "批"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "4. 填报批次解读"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "批次规则"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card",
            "text-justify"
          ],
          "components": "${strategyGuide.provincialNote!\"本省填报提示...\"}<br/>${ai.batchInfo.suggestion!\"\"}",
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff",
            "text-align": "justify"
          }
        }
      ]
    },
    "freemarker": "<#if ai.batchInfo??>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">批</div></td>\n    <td class=\"sec-name\">4. 填报批次解读</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">批次规则</span></td>\n  </tr></table>\n  <div class=\"card text-justify\">\n    <#if strategyGuide?? && strategyGuide.provincialNote??>${strategyGuide.provincialNote}<br/></#if>\n    ${ai.batchInfo.suggestion!\"\"}\n  </div>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_rationality",
      "resultKey": "ai.batchInfo"
    }
  },
  {
    "id": "dd-e1-card5",
    "label": "卡5·专业解读",
    "hint": "TOP专业 × AI解读（视力/体能/意向/评价）",
    "category": "E1·就业",
    "typeCode": "e1_major_insight",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef3c7\" stroke=\"#d97706\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#d97706\">专</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_major_insight"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "专"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "5. 专业解读"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "高频专业"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "components": "[#if recommendMajors?? && recommendMajors.majors??][#list recommendMajors.majors as m]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            },
            {
              "tagName": "table",
              "classes": [
                "major-head-table"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:collapse;margin-top:8px;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:44px;"
                      },
                      "components": [
                        {
                          "tagName": "span",
                          "classes": [
                            "major-top"
                          ],
                          "components": "TOP 1",
                          "style": {
                            "display": "inline-block",
                            "background": "#2563eb",
                            "color": "#fff",
                            "border-radius": "4px",
                            "font-size": "12px",
                            "font-weight": "bold",
                            "padding": "2px 8px"
                          }
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "classes": [
                        "major-name"
                      ],
                      "components": "${m.majorName!\"专业\"}"
                    },
                    {
                      "tagName": "td",
                      "classes": [
                        "major-cat"
                      ],
                      "components": "${m.matchReason!\"\"}"
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "quote-box"
              ],
              "components": "${m.majorName!\"专业\"} 的个性化解读（视力/体能/意向/评价）将在生成时填充",
              "style": {
                "margin": "8px 0 0 26px",
                "padding": "8px 12px",
                "background": "#f8fafc",
                "border-left": "3px solid #2563eb",
                "border-radius": "0 8px 8px 0",
                "color": "#555",
                "font-size": "12px"
              }
            },
            {
              "tagName": "div",
              "components": "[/#list][/#if]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<#if recommendMajors?? && recommendMajors.majors??>\n<#assign topMajors = recommendMajors.majors>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">专</div></td>\n    <td class=\"sec-name\">5. 专业解读</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">TOP${topMajors?size} 高频专业</span></td>\n  </tr></table>\n  <#list topMajors as m>\n  <div class=\"card\">\n    <table class=\"major-head-table\"><tr>\n      <td style=\"width:44px;\"><span class=\"major-top\">TOP ${m_index + 1}</span></td>\n      <td class=\"major-name\">${m.majorName!\"-\"}</td>\n      <td class=\"major-cat\">${m.matchReason!\"\"}</td>\n    </tr></table>\n    <#if ai?? && ai.majorInsights??>\n      <#list ai.majorInsights as mi>\n        <#if (mi.majorName!\"\") == (m.majorName!\"\")>\n          <#if mi.visionText??><div class=\"quote-box\">${mi.visionText}</div></#if>\n          <#if mi.bodyText??><div class=\"quote-box\">${mi.bodyText}</div></#if>\n          <#if mi.intentText??><div class=\"quote-box\">${mi.intentText}</div></#if>\n          <#if mi.evalText??><div class=\"quote-box\" style=\"border-left-color:#22c55e;\">${mi.evalText}</div></#if>\n        </#if>\n      </#list>\n    </#if>\n  </div>\n  </#list>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_major_insight",
      "resultKey": "ai.majorInsights"
    }
  },
  {
    "id": "dd-e1-card6",
    "label": "卡6·薪酬趋势",
    "hint": "SVG折线图 + 各专业年薪对比",
    "category": "E1·就业",
    "typeCode": "e1_salary_chart",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef3c7\" stroke=\"#d97706\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#d97706\">薪</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_salary_chart"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "薪"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "6. 薪酬趋势"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "折线图对比"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "chart-box"
          ],
          "style": {
            "border": "1px solid #eef1f6",
            "border-radius": "10px",
            "padding": "12px",
            "margin-top": "10px",
            "background": "#fff",
            "text-align": "center",
            "color": "#9ca3af",
            "font-size": "12px",
            "min-height": "160px"
          },
          "components": "薪酬折线图（由 AI 生成 SVG 数据后自动填充）"
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "components": "[#if recommendMajors?? && recommendMajors.majors??][#list recommendMajors.majors as m]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            },
            {
              "tagName": "table",
              "classes": [
                "mdata-head-table"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:collapse;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:12px;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "mdata-dot"
                          ],
                          "style": {
                            "width": "10px",
                            "height": "10px",
                            "border-radius": "5px",
                            "background": "#2563eb"
                          }
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "classes": [
                        "mdata-name"
                      ],
                      "components": "${m.majorName!\"专业\"}"
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "text-align:right;"
                      },
                      "components": [
                        {
                          "tagName": "span",
                          "classes": [
                            "mdata-tag"
                          ],
                          "components": "五年增幅 +xx%"
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "table",
              "classes": [
                "data-3col"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:collapse;margin-top:8px;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;text-align:center;padding:4px 0;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "data-label"
                          ],
                          "components": "应届起薪(年薪)"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "data-value"
                          ],
                          "components": "${m.avgSalary!\"-\"}"
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;text-align:center;padding:4px 0;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "data-label"
                          ],
                          "components": "毕业三年(年薪)"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "data-value"
                          ],
                          "components": "${m.avgThreeSalary!\"-\"}"
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;text-align:center;padding:4px 0;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "data-label"
                          ],
                          "components": "毕业五年(年薪)"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "data-value"
                          ],
                          "components": "${m.avgFiveSalary!\"-\"}"
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "components": "[/#list][/#if]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">薪</div></td>\n    <td class=\"sec-name\">6. 薪酬趋势</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">折线图对比</span></td>\n  </tr></table>\n  <#if topMajors??>\n  <#if ai.salaryChart??>\n  <#assign sc = ai.salaryChart>\n  <div class=\"chart-box svg-chart\">\n    <div class=\"chart-legend\"><#list sc.lines as l><span class=\"legend-dot\" style=\"background:${l.color};\"></span>${l.name}</#list></div>\n    <svg width=\"${sc.width}\" height=\"${sc.height}\" viewBox=\"0 0 ${sc.width} ${sc.height}\">\n      <#list sc.yTicks as t><line x1=\"60\" y1=\"${t.y}\" x2=\"680\" y2=\"${t.y}\" stroke=\"#e5e9f0\" stroke-width=\"1\"/><text x=\"45\" y=\"${t.y + 4}\" font-size=\"10\" fill=\"#9ca3af\" text-anchor=\"end\">${t.label}</text></#list>\n      <#list sc.xLabels as xl><text x=\"${xl.x}\" y=\"${sc.xLabelY}\" font-size=\"11\" fill=\"#6b7280\" text-anchor=\"middle\">${xl.label}</text></#list>\n      <#list sc.lines as l><polyline points=\"${l.points}\" fill=\"none\" stroke=\"${l.color}\" stroke-width=\"2.5\"/><#list l.dots as d><circle cx=\"${d.x}\" cy=\"${d.y}\" r=\"4\" fill=\"${l.color}\"/></#list></#list>\n    </svg>\n  </div>\n  <#elseif ai.chart_salary_png??>\n  <div class=\"chart-box png-chart\"><img src=\"data:image/png;base64,${ai.chart_salary_png}\" style=\"width:100%;display:block\" alt=\"薪酬趋势图\"/></div>\n  </#if>\n  <#list topMajors as m>\n  <div class=\"card\">\n    <table class=\"mdata-head-table\"><tr>\n      <td style=\"width:12px;\"><div class=\"mdata-dot\" style=\"background:${palette[m_index % 5]};\"></div></td>\n      <td class=\"mdata-name\">${m.majorName!\"-\"}</td>\n      <td style=\"text-align:right;\"><#if (m.avgSalary!0)?number gt 0><span class=\"mdata-tag\">五年增幅 +${(((m.avgFiveSalary?number / m.avgSalary?number) - 1) * 100)?round}%</span></#if></td>\n    </tr></table>\n    <table class=\"data-3col\"><tr>\n      <td><div class=\"data-label\">应届起薪(年薪)</div><div class=\"data-value\">${fmtWan(m.avgSalary!0)}</div></td>\n      <td><div class=\"data-label\">毕业三年(年薪)</div><div class=\"data-value\">${fmtWan(m.avgThreeSalary!0)}</div></td>\n      <td><div class=\"data-label\">毕业五年(年薪)</div><div class=\"data-value\">${fmtWan(m.avgFiveSalary!0)}</div></td>\n    </tr></table>\n  </div>\n  </#list>\n  </#if>\n</div>",
    "dataSource": {
      "type": "AI",
      "model": "zy_employment",
      "resultKey": "ai.salaryChart"
    }
  },
  {
    "id": "dd-e1-card7",
    "label": "卡7·就业趋势",
    "hint": "SVG折线图 + 各专业就业率",
    "category": "E1·就业",
    "typeCode": "e1_employment_chart",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef3c7\" stroke=\"#d97706\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#d97706\">业</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_employment_chart"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "业"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "7. 就业趋势"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "折线图对比"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "chart-box"
          ],
          "style": {
            "border": "1px solid #eef1f6",
            "border-radius": "10px",
            "padding": "12px",
            "margin-top": "10px",
            "background": "#fff",
            "text-align": "center",
            "color": "#9ca3af",
            "font-size": "12px",
            "min-height": "160px"
          },
          "components": "就业趋势折线图（由 AI 生成 SVG 数据后自动填充）"
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "components": "[#if recommendMajors?? && recommendMajors.majors??][#list recommendMajors.majors as m]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            },
            {
              "tagName": "table",
              "classes": [
                "mdata-head-table"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:collapse;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "classes": [
                        "mdata-name"
                      ],
                      "components": "${m.majorName!\"专业\"} 就业率: ${m.employmentRate!\"-\"}"
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "text-align:right;"
                      },
                      "components": [
                        {
                          "tagName": "span",
                          "classes": [
                            "mdata-tag"
                          ],
                          "components": "近三年 增长 ${m.empGrowth!\"-\"}"
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "note-box"
              ],
              "components": "*${ai.employmentTrend.overallTrend!\"\"}",
              "style": {
                "margin-top": "10px",
                "background": "#eff6ff",
                "border-radius": "8px",
                "padding": "8px 12px",
                "font-size": "11px",
                "color": "#3b6fd4"
              }
            },
            {
              "tagName": "div",
              "components": "[/#list][/#if]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">业</div></td>\n    <td class=\"sec-name\">7. 就业趋势</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">折线图对比</span></td>\n  </tr></table>\n  <#if topMajors??>\n  <#if ai.empChart??>\n  <#assign ec = ai.empChart>\n  <div class=\"chart-box svg-chart\">\n    <div class=\"chart-legend\"><#list ec.lines as l><span class=\"legend-dot\" style=\"background:${l.color};\"></span>${l.name}</#list></div>\n    <svg width=\"${ec.width}\" height=\"${ec.height}\" viewBox=\"0 0 ${ec.width} ${ec.height}\">\n      <#list ec.yTicks as t><line x1=\"60\" y1=\"${t.y}\" x2=\"680\" y2=\"${t.y}\" stroke=\"#e5e9f0\" stroke-width=\"1\"/><text x=\"45\" y=\"${t.y + 4}\" font-size=\"10\" fill=\"#9ca3af\" text-anchor=\"end\">${t.label}</text></#list>\n      <#list ec.xLabels as xl><text x=\"${xl.x}\" y=\"${ec.xLabelY}\" font-size=\"11\" fill=\"#6b7280\" text-anchor=\"middle\">${xl.label}</text></#list>\n      <#list ec.lines as l><polyline points=\"${l.points}\" fill=\"none\" stroke=\"${l.color}\" stroke-width=\"2.5\"/><#list l.dots as d><circle cx=\"${d.x}\" cy=\"${d.y}\" r=\"4\" fill=\"${l.color}\"/></#list></#list>\n    </svg>\n  </div>\n  <#elseif ai.chart_employment_png??>\n  <div class=\"chart-box png-chart\"><img src=\"data:image/png;base64,${ai.chart_employment_png}\" style=\"width:100%;display:block\" alt=\"就业趋势图\"/></div>\n  </#if>\n  <#list topMajors as m>\n  <div class=\"card\">\n    <table class=\"mdata-head-table\"><tr>\n      <td class=\"mdata-name\">${m.majorName!\"-\"} <span style=\"font-size:11px;color:#6b7280;\">就业率: <b>${m.employmentRate!\"-\"}</b></span></td>\n      <td style=\"text-align:right;\"><#if m.empGrowth??><span class=\"mdata-tag\">近三年 增长 ${m.empGrowth}</span></#if></td>\n    </tr></table>\n  </div>\n  </#list>\n  <#if ai.employmentTrend?? && ai.employmentTrend.overallTrend??>\n  <div class=\"note-box\">*${ai.employmentTrend.overallTrend}</div>\n  </#if>\n  </#if>\n</div>",
    "dataSource": {
      "type": "AI",
      "model": "zy_employment",
      "resultKey": "ai.empChart"
    }
  },
  {
    "id": "dd-e1-card8",
    "label": "卡8·行业分布",
    "hint": "各专业毕业生行业去向条形图",
    "category": "E1·就业",
    "typeCode": "e1_industry_bar",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef3c7\" stroke=\"#d97706\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#d97706\">行</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_industry_bar"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "行"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "8. 就业行业分布"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "行业去向图解"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "components": "[#if recommendMajors?? && recommendMajors.majors??][#list recommendMajors.majors as m]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            },
            {
              "tagName": "div",
              "components": "【${m.majorName!\"专业\"}】毕业去向分布",
              "style": {
                "font-size": "13px",
                "font-weight": "bold",
                "color": "#1f2937",
                "margin": "8px 0"
              }
            },
            {
              "tagName": "div",
              "classes": [
                "bar-row"
              ],
              "style": {
                "margin-top": "10px"
              },
              "components": [
                {
                  "tagName": "table",
                  "classes": [
                    "bar-label-table"
                  ],
                  "attributes": {
                    "style": "width:100%;border-collapse:collapse;"
                  },
                  "components": [
                    {
                      "tagName": "tr",
                      "components": [
                        {
                          "tagName": "td",
                          "classes": [
                            "bar-label"
                          ],
                          "components": "行业名称"
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "bar-pct"
                          ],
                          "components": "xx%"
                        }
                      ]
                    }
                  ]
                },
                {
                  "tagName": "div",
                  "classes": [
                    "bar-track"
                  ],
                  "style": {
                    "background": "#f1f3f7",
                    "border-radius": "6px",
                    "height": "12px",
                    "margin-top": "4px"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "bar-fill"
                      ],
                      "style": {
                        "height": "12px",
                        "border-radius": "6px",
                        "width": "50%",
                        "background": "#2563eb"
                      }
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "components": "[/#list][/#if]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<#if topMajors?? && topMajors?filter(m -> m.industries?? && (m.industries?size gt 0))?size gt 0>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">行</div></td>\n    <td class=\"sec-name\">8. 就业行业分布</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">行业去向图解</span></td>\n  </tr></table>\n  <#list topMajors as m>\n    <#if m.industries?? && (m.industries?size gt 0)>\n    <div class=\"card\">\n      <table class=\"mdata-head-table\"><tr><td class=\"mdata-name\" style=\"padding-left:0;\">【${m.majorName!\"-\"}】毕业去向分布</td></tr></table>\n      <#list m.industries as ind>\n      <div class=\"bar-row\">\n        <table class=\"bar-label-table\"><tr><td class=\"bar-label\">${ind.name!\"\"}</td><td class=\"bar-pct\">${ind.pct!0}%</td></tr></table>\n        <div class=\"bar-track\"><div class=\"bar-fill\" style=\"width:${ind.pct!0}%; background:${palette[ind_index % 5]};\"></div></div>\n      </div>\n      </#list>\n    </div>\n    </#if>\n  </#list>\n</div>\n</#if>",
    "dataSource": {
      "type": "REMOTE",
      "dataView": "recommend_majors",
      "resultKey": "recommendMajors.majors.industries"
    }
  },
  {
    "id": "dd-e1-card9",
    "label": "卡9·适合职位",
    "hint": "每个专业对口的推荐岗位（2列网格）",
    "category": "E1·就业",
    "typeCode": "e1_job_grid",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef3c7\" stroke=\"#d97706\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#d97706\">职</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_job_grid"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "职"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "9. 适合的职位"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "专业 × 职位方向"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "padding": "14px 16px",
            "margin-top": "10px",
            "background": "#fff"
          },
          "components": [
            {
              "tagName": "div",
              "components": "[#if recommendMajors?? && recommendMajors.majors??][#list recommendMajors.majors as m]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            },
            {
              "tagName": "div",
              "components": "【${m.majorName!\"专业\"}】对口推荐岗位",
              "style": {
                "margin-top": "8px",
                "font-size": "12px",
                "color": "#2563eb",
                "font-weight": "bold"
              }
            },
            {
              "tagName": "table",
              "classes": [
                "job-grid"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:separate;border-spacing:8px 8px;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "classes": [
                        "job-cell"
                      ],
                      "attributes": {
                        "style": "width:50%;vertical-align:top;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "job-card"
                          ],
                          "style": {
                            "border": "1px solid #e5e9f0",
                            "border-radius": "10px",
                            "padding": "12px 14px",
                            "background": "#fff"
                          },
                          "components": [
                            {
                              "tagName": "div",
                              "classes": [
                                "job-name"
                              ],
                              "components": "职位名称"
                            },
                            {
                              "tagName": "div",
                              "classes": [
                                "job-salary"
                              ],
                              "components": "xxk - xxk"
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "classes": [
                        "job-cell"
                      ],
                      "attributes": {
                        "style": "width:50%;vertical-align:top;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "job-card"
                          ],
                          "style": {
                            "border": "1px solid #e5e9f0",
                            "border-radius": "10px",
                            "padding": "12px 14px",
                            "background": "#fff"
                          },
                          "components": [
                            {
                              "tagName": "div",
                              "classes": [
                                "job-name"
                              ],
                              "components": "职位名称"
                            },
                            {
                              "tagName": "div",
                              "classes": [
                                "job-salary"
                              ],
                              "components": "xxk - xxk"
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "components": "[/#list][/#if]",
              "style": {
                "font-family": "monospace",
                "font-size": "11px",
                "color": "#9ca3af"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<#if topMajors??>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">职</div></td>\n    <td class=\"sec-name\">9. 适合的职位</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">${topMajors?size}专业 × 职位方向</span></td>\n  </tr></table>\n  <#list topMajors as m>\n  <div style=\"margin-top:8px; font-size:12px; color:#2563eb; font-weight:bold;\">【${m.majorName!\"-\"}】对口推荐岗位</div>\n    <#if m.jobs?? && (m.jobs?size gt 0)>\n    <table class=\"job-grid\">\n      <#list m.jobs?chunk(2) as row>\n      <tr>\n        <#list row as j>\n        <td class=\"job-cell\">\n          <div class=\"job-card\">\n            <div class=\"job-name\">${j.name!\"\"}<#if j.badge??><span class=\"job-badge\">${j.badge}</span></#if></div>\n            <#if j.salary??><div class=\"job-salary\">${j.salary}<#if j.demand??><span class=\"job-req\">需求: ${j.demand}</span></#if></div></#if>\n            <#if j.desc??><div class=\"job-desc\">${j.desc}</div></#if>\n            <#if j.tags??><div><#list j.tags as t><span class=\"tag\">${t}</span></#list></div></#if>\n          </div>\n        </td>\n        </#list>\n        <#if row?size == 1><td class=\"job-cell\"></td></#if>\n      </tr>\n      </#list>\n    </table>\n    <#elseif m.careers?? && (m.careers?size gt 0)>\n    <div style=\"margin-top:6px;\"><#list m.careers as c><span class=\"tag\" style=\"font-size:12px;line-height:22px;\">${c}</span></#list></div>\n    </#if>\n  </#list>\n</div>\n</#if>",
    "dataSource": {
      "type": "REMOTE",
      "dataView": "recommend_majors",
      "resultKey": "recommendMajors.majors.jobs"
    }
  },
  {
    "id": "dd-e1-card10",
    "label": "卡10·冲稳保",
    "hint": "冲/稳/保 三档推荐 + 录取历史对比",
    "category": "E1·推荐",
    "typeCode": "e1_recommendation",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#fef2f2\" stroke=\"#ef4444\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#ef4444\">投</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_recommendation"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "投"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "10. 最有机会投档志愿"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "冲稳保梯队"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "zny-card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "margin-top": "12px",
            "background": "#fff",
            "border-left": "4px solid #ef4444"
          },
          "components": [
            {
              "tagName": "div",
              "classes": [
                "zny-head"
              ],
              "style": {
                "padding": "12px 14px 8px 14px;"
              },
              "components": [
                {
                  "tagName": "table",
                  "classes": [
                    "zny-head-table"
                  ],
                  "attributes": {
                    "style": "width:100%;border-collapse:collapse;"
                  },
                  "components": [
                    {
                      "tagName": "tr",
                      "components": [
                        {
                          "tagName": "td",
                          "attributes": {
                            "style": "width:64px;"
                          },
                          "components": [
                            {
                              "tagName": "span",
                              "classes": [
                                "zny-level"
                              ],
                              "components": "冲 · 层次标杆",
                              "style": {
                                "background": "#ef4444",
                                "border-radius": "6px",
                                "color": "#fff",
                                "font-size": "12px",
                                "font-weight": "bold",
                                "padding": "3px 10px"
                              }
                            }
                          ]
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-school"
                          ],
                          "components": "${recommendation.rush.universityName!\"院校\"}"
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-prob"
                          ],
                          "components": "录取概率约 xx%",
                          "style": {
                            "color": "#ef4444",
                            "font-size": "12px",
                            "font-weight": "bold",
                            "text-align": "right"
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "zny-major"
              ],
              "components": "投档意向专业：${recommendation.rush.majorName!\"专业\"}",
              "style": {
                "margin": "0 14px",
                "background": "#f8fafc",
                "border-radius": "8px",
                "padding": "6px 12px",
                "font-size": "12px",
                "color": "#374151"
              }
            },
            {
              "tagName": "div",
              "classes": [
                "zny-body"
              ],
              "style": {
                "padding": "10px 14px 12px 14px",
                "border-top": "1px dashed #eef1f6"
              },
              "components": [
                {
                  "tagName": "div",
                  "classes": [
                    "zny-analysis"
                  ],
                  "components": "位次对比分析：${recommendation.rush.comment!\"-\"}"
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "zny-card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "margin-top": "12px",
            "background": "#fff",
            "border-left": "4px solid #2563eb"
          },
          "components": [
            {
              "tagName": "div",
              "classes": [
                "zny-head"
              ],
              "style": {
                "padding": "12px 14px 8px 14px;"
              },
              "components": [
                {
                  "tagName": "table",
                  "classes": [
                    "zny-head-table"
                  ],
                  "attributes": {
                    "style": "width:100%;border-collapse:collapse;"
                  },
                  "components": [
                    {
                      "tagName": "tr",
                      "components": [
                        {
                          "tagName": "td",
                          "attributes": {
                            "style": "width:64px;"
                          },
                          "components": [
                            {
                              "tagName": "span",
                              "classes": [
                                "zny-level"
                              ],
                              "components": "稳 · 层次标杆",
                              "style": {
                                "background": "#2563eb",
                                "border-radius": "6px",
                                "color": "#fff",
                                "font-size": "12px",
                                "font-weight": "bold",
                                "padding": "3px 10px"
                              }
                            }
                          ]
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-school"
                          ],
                          "components": "${recommendation.steady.universityName!\"院校\"}"
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-prob"
                          ],
                          "components": "录取概率约 xx%",
                          "style": {
                            "color": "#2563eb",
                            "font-size": "12px",
                            "font-weight": "bold",
                            "text-align": "right"
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "zny-major"
              ],
              "components": "投档意向专业：${recommendation.steady.majorName!\"专业\"}",
              "style": {
                "margin": "0 14px",
                "background": "#f8fafc",
                "border-radius": "8px",
                "padding": "6px 12px",
                "font-size": "12px",
                "color": "#374151"
              }
            },
            {
              "tagName": "div",
              "classes": [
                "zny-body"
              ],
              "style": {
                "padding": "10px 14px 12px 14px",
                "border-top": "1px dashed #eef1f6"
              },
              "components": [
                {
                  "tagName": "div",
                  "classes": [
                    "zny-analysis"
                  ],
                  "components": "位次对比分析：${recommendation.steady.comment!\"-\"}"
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "zny-card"
          ],
          "style": {
            "border": "1px solid #e5e9f0",
            "border-radius": "10px",
            "margin-top": "12px",
            "background": "#fff",
            "border-left": "4px solid #22c55e"
          },
          "components": [
            {
              "tagName": "div",
              "classes": [
                "zny-head"
              ],
              "style": {
                "padding": "12px 14px 8px 14px;"
              },
              "components": [
                {
                  "tagName": "table",
                  "classes": [
                    "zny-head-table"
                  ],
                  "attributes": {
                    "style": "width:100%;border-collapse:collapse;"
                  },
                  "components": [
                    {
                      "tagName": "tr",
                      "components": [
                        {
                          "tagName": "td",
                          "attributes": {
                            "style": "width:64px;"
                          },
                          "components": [
                            {
                              "tagName": "span",
                              "classes": [
                                "zny-level"
                              ],
                              "components": "保 · 层次标杆",
                              "style": {
                                "background": "#22c55e",
                                "border-radius": "6px",
                                "color": "#fff",
                                "font-size": "12px",
                                "font-weight": "bold",
                                "padding": "3px 10px"
                              }
                            }
                          ]
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-school"
                          ],
                          "components": "${recommendation.safety.universityName!\"院校\"}"
                        },
                        {
                          "tagName": "td",
                          "classes": [
                            "zny-prob"
                          ],
                          "components": "录取概率约 xx%",
                          "style": {
                            "color": "#22c55e",
                            "font-size": "12px",
                            "font-weight": "bold",
                            "text-align": "right"
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "classes": [
                "zny-major"
              ],
              "components": "投档意向专业：${recommendation.safety.majorName!\"专业\"}",
              "style": {
                "margin": "0 14px",
                "background": "#f8fafc",
                "border-radius": "8px",
                "padding": "6px 12px",
                "font-size": "12px",
                "color": "#374151"
              }
            },
            {
              "tagName": "div",
              "classes": [
                "zny-body"
              ],
              "style": {
                "padding": "10px 14px 12px 14px",
                "border-top": "1px dashed #eef1f6"
              },
              "components": [
                {
                  "tagName": "div",
                  "classes": [
                    "zny-analysis"
                  ],
                  "components": "位次对比分析：${recommendation.safety.comment!\"-\"}"
                }
              ]
            }
          ]
        }
      ]
    },
    "freemarker": "<#if recommendation??>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">投</div></td>\n    <td class=\"sec-name\">10. 最有机会投档志愿</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">冲稳保梯队</span></td>\n  </tr></table>\n  <#macro znyCard rv level levelColor>\n    <#assign ar = (rv.admissionRate!\"0\")?number>\n    <div class=\"zny-card\">\n      <div class=\"zny-head\">\n        <table class=\"zny-head-table\"><tr>\n          <td style=\"width:64px;\"><span class=\"zny-level\" style=\"background:${levelColor};\">${level} · 层次标杆</span></td>\n          <td class=\"zny-school\">${rv.universityName!\"-\"}</td>\n          <td class=\"zny-prob\" style=\"color:${levelColor};\">录取概率约 <#if ar lt 1>${(ar * 100)?round}<#else>${ar}</#if>%</td>\n        </tr></table>\n      </div>\n      <div class=\"zny-major\">投档意向专业：<b>${rv.majorName!\"-\"}</b></div>\n      <div class=\"zny-body\"><div class=\"zny-analysis\">位次对比分析：${rv.comment!\"\"}</div></div>\n    </div>\n  </#macro>\n  <#if recommendation.rush?? && recommendation.rush?is_hash><@znyCard rv=recommendation.rush level=\"冲\" levelColor=\"#ef4444\"/></#if>\n  <#if recommendation.steady?? && recommendation.steady?is_hash><@znyCard rv=recommendation.steady level=\"稳\" levelColor=\"#2563eb\"/></#if>\n  <#if recommendation.safety?? && recommendation.safety?is_hash><@znyCard rv=recommendation.safety level=\"保\" levelColor=\"#22c55e\"/></#if>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_recommend",
      "resultKey": "recommendation"
    }
  },
  {
    "id": "dd-e1-card11",
    "label": "卡11·总结建议",
    "hint": "综合评级评分卡 + 诊断结论 + 操作建议",
    "category": "E1·推荐",
    "typeCode": "e1_conclusion",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"3\" y=\"3\" width=\"18\" height=\"18\" rx=\"3\" fill=\"#1f3d7a\"/><text x=\"6\" y=\"16\" font-size=\"10\" fill=\"#ffd34d\">结</text></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "sec"
      ],
      "attributes": {
        "data-section-type": "e1_conclusion"
      },
      "components": [
        {
          "tagName": "table",
          "classes": [
            "sec-title-table"
          ],
          "attributes": {
            "style": "width:100%;border-collapse:collapse;"
          },
          "components": [
            {
              "tagName": "tr",
              "components": [
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "width:26px;"
                  },
                  "components": [
                    {
                      "tagName": "div",
                      "classes": [
                        "sec-icon"
                      ],
                      "attributes": {
                        "style": "background:#2563eb;"
                      },
                      "components": "结"
                    }
                  ]
                },
                {
                  "tagName": "td",
                  "classes": [
                    "sec-name"
                  ],
                  "components": "11. 总结与核心建议"
                },
                {
                  "tagName": "td",
                  "attributes": {
                    "style": "text-align:right;"
                  },
                  "components": [
                    {
                      "tagName": "span",
                      "classes": [
                        "sec-badge"
                      ],
                      "components": "终审评估"
                    }
                  ]
                }
              ]
            }
          ]
        },
        {
          "tagName": "div",
          "classes": [
            "score-card"
          ],
          "style": {
            "background": "#1f3d7a",
            "border-radius": "12px",
            "padding": "20px 18px",
            "margin-top": "10px",
            "color": "#ffffff",
            "text-align": "center"
          },
          "components": [
            {
              "tagName": "div",
              "classes": [
                "score-title"
              ],
              "components": "高考志愿表综合评分与评估结果",
              "style": {
                "font-size": "14px",
                "letter-spacing": "1px",
                "color": "#dbe4f5"
              }
            },
            {
              "tagName": "div",
              "classes": [
                "score-grade"
              ],
              "components": "综合评级：${ai.conclusionAdvice.grade!\"A+ 级\"}",
              "style": {
                "font-size": "26px",
                "font-weight": "bold",
                "color": "#ffd34d",
                "margin-top": "4px"
              }
            },
            {
              "tagName": "table",
              "classes": [
                "score-3col"
              ],
              "attributes": {
                "style": "width:100%;border-collapse:separate;border-spacing:8px 0;margin-top:14px;"
              },
              "components": [
                {
                  "tagName": "tr",
                  "components": [
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;background:#2a4d92;border-radius:8px;padding:10px 6px;text-align:center;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "score-num"
                          ],
                          "components": "${student.score!\"-\"} 分 / ${student.rank!\"-\"}"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "score-cap"
                          ],
                          "components": "考生成绩 / 全省位次"
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;background:#2a4d92;border-radius:8px;padding:10px 6px;text-align:center;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "score-num"
                          ],
                          "components": "超越 ${student.beatPercent!\"-\"} 考生"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "score-cap"
                          ],
                          "components": "全省竞争力水位"
                        }
                      ]
                    },
                    {
                      "tagName": "td",
                      "attributes": {
                        "style": "width:33%;background:#2a4d92;border-radius:8px;padding:10px 6px;text-align:center;"
                      },
                      "components": [
                        {
                          "tagName": "div",
                          "classes": [
                            "score-num"
                          ],
                          "components": "${batch!\"-\"}"
                        },
                        {
                          "tagName": "div",
                          "classes": [
                            "score-cap"
                          ],
                          "components": "目标院校梯队定位"
                        }
                      ]
                    }
                  ]
                }
              ]
            },
            {
              "tagName": "div",
              "components": "专家总评：${ai.conclusionAdvice.overallSummary!\"\"}",
              "style": {
                "margin-top": "14px",
                "font-size": "11px",
                "color": "#dbe4f5",
                "line-height": "1.7",
                "text-align": "justify"
              }
            }
          ]
        }
      ]
    },
    "freemarker": "<#if ai.conclusionAdvice??>\n<#assign ca = ai.conclusionAdvice>\n<div class=\"sec\">\n  <table class=\"sec-title-table\"><tr>\n    <td style=\"width:26px;\"><div class=\"sec-icon\" style=\"background:#2563eb;\">结</div></td>\n    <td class=\"sec-name\">11. 总结与核心建议</td>\n    <td style=\"text-align:right;\"><span class=\"sec-badge\">终审评估</span></td>\n  </tr></table>\n  <div class=\"score-card\">\n    <div class=\"score-title\">高考志愿表综合评分与评估结果</div>\n    <div class=\"score-grade\">综合评级：${ca.grade!\"评估中\"}</div>\n    <table class=\"score-3col\"><tr>\n      <td><div class=\"score-num\">${tScore} 分 / ${rnk}</div><div class=\"score-cap\">考生成绩 / 全省位次</div></td>\n      <td><div class=\"score-num\"><#if student.beatPercent??>超越 ${student.beatPercent}% 考生<#else>-</#if></div><div class=\"score-cap\">全省竞争力水位</div></td>\n      <td><div class=\"score-num\">${batch!\"-\"}</div><div class=\"score-cap\">目标院校梯队定位</div></td>\n    </tr></table>\n    <div style=\"margin-top:14px; font-size:11px; color:#dbe4f5; line-height:1.7; text-align:justify;\">专家总评：${ca.overallSummary!\"\"}</div>\n  </div>\n  <#if ca.conclusions?? && (ca.conclusions?size gt 0)>\n  <div style=\"margin-top:14px; font-size:13px; font-weight:bold; color:#1f2937;\">● 关键性诊断结论</div>\n  <#list ca.conclusions as c>\n  <div class=\"check-item\">\n    <table class=\"check-table\"><tr><td style=\"width:20px;\"><div class=\"concl-num\">${c_index + 1}</div></td><td class=\"check-head\">${c.title!\"\"}</td></tr></table>\n    <div class=\"check-body\">${c.text!\"\"}</div>\n  </div>\n  </#list>\n  </#if>\n  <#if ca.tips?? && (ca.tips?size gt 0)>\n  <div style=\"margin-top:14px; font-size:13px; font-weight:bold; color:#1f2937;\">! 关键性提交与操作建议</div>\n  <#list ca.tips as t>\n  <div class=\"check-item\">\n    <table class=\"check-table\"><tr><td style=\"width:20px;\"><div class=\"tip-icon\">✓</div></td><td class=\"check-head\" style=\"color:#2563eb;\">${t.title!\"\"}</td></tr></table>\n    <div class=\"check-body\">${t.text!\"\"}</div>\n  </div>\n  </#list>\n  </#if>\n</div>\n</#if>",
    "dataSource": {
      "type": "AI",
      "model": "zy_recommend",
      "resultKey": "ai.conclusionAdvice"
    }
  },
  {
    "id": "dd-e1-footer",
    "label": "报告页脚",
    "hint": "底部免责声明",
    "category": "E1·结构",
    "typeCode": "e1_footer",
    "icon": "<svg viewBox=\"0 0 24 24\" width=\"24\" height=\"24\"><rect x=\"2\" y=\"17\" width=\"20\" height=\"3\" rx=\"1\" fill=\"#9ca3af\"/><line x1=\"6\" y1=\"14\" x2=\"18\" y2=\"14\" stroke=\"#d1d5db\" stroke-width=\"1\"/></svg>",
    "content": {
      "tagName": "div",
      "classes": [
        "footer-note"
      ],
      "attributes": {
        "data-section-type": "e1_footer"
      },
      "components": "点点升学 · 志愿填报分析报告 | 本报告基于历史录取数据与公开就业数据生成，仅供志愿填报参考",
      "style": {
        "text-align": "center",
        "color": "#9ca3af",
        "font-size": "10px",
        "border-top": "1px solid #eef1f6",
        "padding-top": "12px",
        "margin-top": "30px"
      }
    },
    "freemarker": "<div class=\"footer-note\">\n  点点升学 · 志愿填报分析报告 | 本报告基于历史录取数据与公开就业数据生成，仅供志愿填报参考\n</div>",
    "dataSource": null
  }
]

export const BASIC_BLOCKS: EditorBlock[] = [
  {
    "id": "container",
    "label": "容器",
    "hint": "装内容的虚线框",
    "category": "布局",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><rect x=\"3\" y=\"4\" width=\"18\" height=\"16\" rx=\"2\" fill=\"none\" stroke=\"#64748b\" stroke-width=\"1.5\"/><rect x=\"6\" y=\"7\" width=\"12\" height=\"3\" rx=\"1\" fill=\"#e2e8f0\"/><rect x=\"6\" y=\"12\" width=\"8\" height=\"2\" rx=\"1\" fill=\"#e2e8f0\"/></svg>",
    "content": {
      "tagName": "div",
      "style": {
        "padding": "20px",
        "min-height": "100px",
        "background": "#f8fafc",
        "border": "1px dashed #d1d5db",
        "border-radius": "8px"
      },
      "attributes": {
        "data-empty": "true"
      }
    }
  },
  {
    "id": "grid-2",
    "label": "两列网格",
    "hint": "左右两栏并排",
    "category": "布局",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><rect x=\"2\" y=\"4\" width=\"9\" height=\"16\" rx=\"1\" fill=\"#e2e8f0\"/><rect x=\"13\" y=\"4\" width=\"9\" height=\"16\" rx=\"1\" fill=\"#e2e8f0\"/></svg>",
    "content": {
      "tagName": "div",
      "style": {
        "display": "grid",
        "grid-template-columns": "1fr 1fr",
        "gap": "15px"
      },
      "components": [
        {
          "tagName": "div",
          "style": {
            "padding": "15px",
            "background": "#f8fafc",
            "border": "1px dashed #d1d5db",
            "border-radius": "6px",
            "min-height": "60px"
          }
        },
        {
          "tagName": "div",
          "style": {
            "padding": "15px",
            "background": "#f8fafc",
            "border": "1px dashed #d1d5db",
            "border-radius": "6px",
            "min-height": "60px"
          }
        }
      ]
    }
  },
  {
    "id": "text",
    "label": "文本",
    "hint": "一段文字",
    "category": "基础",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><text x=\"6\" y=\"17\" font-size=\"14\" fill=\"#64748b\" font-family=\"serif\">T</text><line x1=\"6\" y1=\"19\" x2=\"18\" y2=\"19\" stroke=\"#e2e8f0\" stroke-width=\"2\"/></svg>",
    "content": {
      "type": "text",
      "content": "在此输入文本...",
      "style": {
        "font-size": "14px",
        "line-height": "1.6"
      }
    }
  },
  {
    "id": "heading",
    "label": "标题",
    "hint": "大号加粗标题",
    "category": "基础",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><text x=\"5\" y=\"18\" font-size=\"16\" fill=\"#1a1a2e\" font-weight=\"bold\" font-family=\"serif\">H1</text></svg>",
    "content": {
      "type": "text",
      "tagName": "h2",
      "content": "标题文本",
      "style": {
        "font-size": "18px",
        "color": "#1a1a2e",
        "margin-bottom": "10px"
      }
    }
  },
  {
    "id": "image",
    "label": "图片",
    "hint": "插入一张图",
    "category": "基础",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><rect x=\"3\" y=\"5\" width=\"18\" height=\"14\" rx=\"2\" fill=\"#e2e8f0\"/><circle cx=\"9\" cy=\"10\" r=\"2\" fill=\"#94a3b8\"/><path d=\"M3 15l5-5 4 4 6-6 3 3v5H3z\" fill=\"#cbd5e1\"/></svg>",
    "content": {
      "type": "image",
      "style": {
        "max-width": "100%"
      },
      "attributes": {
        "src": "https://via.placeholder.com/600x200/f8fafc/c9a96e?text=%E5%9B%BE%E7%89%87%E5%8D%A0%E4%BD%8D%E7%AC%A6"
      }
    }
  },
  {
    "id": "divider",
    "label": "分隔线",
    "hint": "上下内容间的横线",
    "category": "基础",
    "media": "<svg viewBox=\"0 0 24 24\" width=\"28\" height=\"28\"><line x1=\"4\" y1=\"12\" x2=\"20\" y2=\"12\" stroke=\"#d1d5db\" stroke-width=\"2\" stroke-linecap=\"round\"/></svg>",
    "content": {
      "tagName": "hr",
      "style": {
        "border": "none",
        "border-top": "1px solid #e2e8f0",
        "margin": "15px 0"
      }
    }
  }
]
