package com.fkw.reportengine.atb.render;

import com.fkw.reportengine.atb.InMemoryReader;
import com.fkw.reportengine.appscope.orchestrator.GenericAgentOrchestrator;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.render.TemplateRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T5-3 角色编排渲染验收探针（可删）：
 * 真实组件模板（V108 后 payload，Base64 内嵌）+ 真实树 merge 绑定（hard 整包 + AG-02/AG-04 文案）。
 * 验证：① 角色文案渲染（班主任点评/一句话结论/本周总说/班主任提醒/习惯引导/下一步）；
 *      ② 硬数据字段与角色文案共存（deep merge 键不冲突，tier 等不被覆盖）；
 *      ③ Agent 降级（DEGRADED_MARKER）时渲染与旧版一致（守卫生效、无标记字符串泄漏）。
 */
class T53RoleOrchestrationRenderProbeTest {

    private static BuilderRenderService service;
    private static final String TREE = new String(java.util.Base64.getDecoder().decode("eyJ0eXBlIjoicGFnZSIsImNoaWxkcmVuIjpbeyJpZCI6Im5fY29uXzAxX3JfMDAwMDEiLCJjb21wb25lbnRDb2RlIjoiY29uXzAxX3JlZGxpZ2h0IiwiZGF0YVNvdXJjZSI6eyJ0eXBlIjoibWVyZ2UiLCJtZXJnZU1vZGUiOiJkZWVwIiwic291cmNlcyI6W3sidHlwZSI6ImFnZW50IiwiYWdlbnRDb2RlIjoieHF6ZF9kMV9yZXBvcnQifSx7InR5cGUiOiJhZ2VudCIsImFnZW50Q29kZSI6ImFnXzA0X2NvbmNsdXNpb25fd3JpdGVyIn1dfX0seyJpZCI6Im5fY29tXzA1X25fMDAwMDEiLCJjb21wb25lbnRDb2RlIjoiY29tXzA1X25leHRfZ3VpZGUiLCJkYXRhU291cmNlIjp7InR5cGUiOiJtZXJnZSIsIm1lcmdlTW9kZSI6ImRlZXAiLCJzb3VyY2VzIjpbeyJ0eXBlIjoiYWdlbnQiLCJhZ2VudENvZGUiOiJ4cXpkX2QxX3JlcG9ydCJ9LHsidHlwZSI6ImFnZW50IiwiYWdlbnRDb2RlIjoiYWdfMDRfY29uY2x1c2lvbl93cml0ZXIifV19fSx7ImlkIjoibl9pbnRfMDJfc18wMDAwMSIsImNvbXBvbmVudENvZGUiOiJpbnRfMDJfc3ViamVjdF9jYXJkIiwiZGF0YVNvdXJjZSI6eyJ0eXBlIjoibWVyZ2UiLCJtZXJnZU1vZGUiOiJkZWVwIiwic291cmNlcyI6W3sidHlwZSI6ImFnZW50IiwiYWdlbnRDb2RlIjoieHF6ZF9kMV9yZXBvcnQifSx7InR5cGUiOiJhZ2VudCIsImFnZW50Q29kZSI6ImFnXzAyX2NsYXNzX3RlYWNoZXIifV19fSx7ImlkIjoibl9jb21fMDRfYV8wMDAwMSIsImNvbXBvbmVudENvZGUiOiJjb21fMDRfYWN0aW9uX2NhcmQiLCJkYXRhU291cmNlIjp7InR5cGUiOiJtZXJnZSIsIm1lcmdlTW9kZSI6ImRlZXAiLCJzb3VyY2VzIjpbeyJ0eXBlIjoiYWdlbnQiLCJhZ2VudENvZGUiOiJ4cXpkX2QxX3JlcG9ydCJ9LHsidHlwZSI6ImFnZW50IiwiYWdlbnRDb2RlIjoiYWdfMDJfY2xhc3NfdGVhY2hlciJ9XX19LHsiaWQiOiJuX2FjdF8wMV93XzAwMDAxIiwiY29tcG9uZW50Q29kZSI6ImFjdF8wMV93ZWVrcGxhbiIsImRhdGFTb3VyY2UiOnsidHlwZSI6Im1lcmdlIiwibWVyZ2VNb2RlIjoiZGVlcCIsInNvdXJjZXMiOlt7InR5cGUiOiJhZ2VudCIsImFnZW50Q29kZSI6InhxemRfZDFfcmVwb3J0In0seyJ0eXBlIjoiYWdlbnQiLCJhZ2VudENvZGUiOiJhZ18wMl9jbGFzc190ZWFjaGVyIn1dfX1dfQ=="), java.nio.charset.StandardCharsets.UTF_8);

    @BeforeAll
    static void setUp() throws Exception {
        InMemoryReader reader = new InMemoryReader();
        reader.published.put("int_02_subject_card", new String(java.util.Base64.getDecoder().decode("eyJjb21wb25lbnRDb2RlIjoiaW50XzAyX3N1YmplY3RfY2FyZCIsImNhdGVnb3J5IjoiYnVzaW5lc3MiLCJjb250YWluZXIiOmZhbHNlLCJwcm9wc1NjaGVtYSI6eyJ0eXBlIjoib2JqZWN0IiwicmVxdWlyZWQiOltdLCJwcm9wZXJ0aWVzIjp7InRpdGxlIjp7InR5cGUiOiJzdHJpbmciLCJ0aXRsZSI6IuWNoeeJh+agh+mimCIsImRlZmF1bHQiOiLpgJDnp5Hnu4bnnIsiLCJtYXhMZW5ndGgiOjMwfX19LCJzdHlsZVNjaGVtYSI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJ0b25lIjp7ImVudW0iOlsiZGVmYXVsdCIsInByaW1hcnkiLCJ3YXJuIiwic3VjY2VzcyJdLCJ0eXBlIjoiZW51bSIsInRpdGxlIjoi6Imy6LCDIiwiZGVmYXVsdCI6ImRlZmF1bHQifSwid2lkdGgiOnsiZW51bSI6WyJub3JtYWwiLCJ3aWRlIiwiZnVsbCJdLCJ0eXBlIjoiZW51bSIsInRpdGxlIjoi5a695bqmIiwiZGVmYXVsdCI6Im5vcm1hbCJ9fX0sImRhdGFTY2hlbWEiOnsidHlwZSI6Im9iamVjdCIsInByb3BlcnRpZXMiOnsiZGlhZ25vc2lzIjp7InR5cGUiOiJzdHJpbmcifSwicG9ydHJhaXRzIjp7InR5cGUiOiJhcnJheSIsIml0ZW1zIjp7InR5cGUiOiJvYmplY3QiLCJwcm9wZXJ0aWVzIjp7InRpZXIiOnsidHlwZSI6InN0cmluZyJ9LCJxdWljayI6eyJ0eXBlIjoic3RyaW5nIn0sInNoaW5lIjp7InR5cGUiOiJzdHJpbmcifSwidGl0bGUiOnsidHlwZSI6InN0cmluZyJ9LCJzdWJqZWN0Ijp7InR5cGUiOiJzdHJpbmcifX19fSwicG9ydHJhaXRDb21tZW50cyI6eyJ0eXBlIjoiYXJyYXkiLCJpdGVtcyI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJjb21tZW50Ijp7InR5cGUiOiJzdHJpbmcifSwic3ViamVjdCI6eyJ0eXBlIjoic3RyaW5nIn19fX19fSwidGVtcGxhdGUiOiI8ZGl2IGNsYXNzPVwiYXRiLWNhcmQgYXRiLWNhcmQtLWFnZW50IGF0Yi10b25lLS0keyhzdHlsZS50b25lISdkZWZhdWx0Jyl9IGF0Yi13aWR0aC0tJHsoc3R5bGUud2lkdGghJ3dpZGUnKX1cIj48aDMgY2xhc3M9XCJhdGItY2FyZF9fdGl0bGVcIj4ke3Byb3BzLnRpdGxlISfpgJDnp5Hnu4bnnIsnfTwvaDM+PCNpZiBkYXRhPz8+PCNpZiBkYXRhLmRpYWdub3Npcz8/PjxkaXYgY2xhc3M9XCJhdGItY2FyZF9fYm9keVwiPiR7ZGF0YS5kaWFnbm9zaXN9PC9kaXY+PC8jaWY+PCNpZiBkYXRhLnBvcnRyYWl0cz8/ICYmIGRhdGEucG9ydHJhaXRzP2hhc19jb250ZW50PjwjbGlzdCBkYXRhLnBvcnRyYWl0cyBhcyBwdD48ZGl2IGNsYXNzPVwiYXRiLXN1YmplY3RcIj48ZGl2IGNsYXNzPVwiYXRiLXN1YmplY3RfX2hlYWRcIj48Yj4keyhwdC5zdWJqZWN0KSEnJ308L2I+PHNwYW4gY2xhc3M9XCJhdGItcGlsbFwiPiR7KHB0LnRpZXIpIScnfTwvc3Bhbj48L2Rpdj48I2lmIHB0LnRpdGxlPz8+PGRpdiBjbGFzcz1cImF0Yi1zdWJqZWN0X190aXRsZVwiPiR7cHQudGl0bGV9PC9kaXY+PC8jaWY+PCNpZiBwdC5xdWljaz8/PjxkaXYgY2xhc3M9XCJhdGItc3ViamVjdF9fbGluZVwiPjxzcGFuIGNsYXNzPVwiYXRiLXN1YmplY3RfX2tcIj7lv6vpgJ/kuIrliIY8L3NwYW4+JHtwdC5xdWlja308L2Rpdj48LyNpZj48I2lmIHB0LnNoaW5lPz8+PGRpdiBjbGFzcz1cImF0Yi1zdWJqZWN0X19saW5lXCI+PHNwYW4gY2xhc3M9XCJhdGItc3ViamVjdF9fa1wiPumXquWFieeCuTwvc3Bhbj4ke3B0LnNoaW5lfTwvZGl2PjwvI2lmPjwjaWYgZGF0YS5wb3J0cmFpdENvbW1lbnRzPz8gJiYgZGF0YS5wb3J0cmFpdENvbW1lbnRzP2hhc19jb250ZW50PjwjbGlzdCBkYXRhLnBvcnRyYWl0Q29tbWVudHMgYXMgcGM+PCNpZiBwYy5jb21tZW50Pz8gJiYgcGMuc3ViamVjdD8/ICYmIHBjLnN1YmplY3QgPT0gKHB0LnN1YmplY3QpIScnPjxkaXYgY2xhc3M9XCJhdGItc3ViamVjdF9fbGluZVwiPjxzcGFuIGNsYXNzPVwiYXRiLXN1YmplY3RfX2tcIj7nj63kuLvku7vngrnor4Q8L3NwYW4+JHtwYy5jb21tZW50fTwvZGl2PjwvI2lmPjwvI2xpc3Q+PC8jaWY+PC9kaXY+PC8jbGlzdD48I2Vsc2U+PGRpdiBjbGFzcz1cImF0Yi1kZWdyYWRlZFwiPumAkOenkeeUu+WDj+aaguacqueUn+aIkOOAgjwvZGl2PjwvI2lmPjwjZWxzZT48ZGl2IGNsYXNzPVwiYXRiLWRlZ3JhZGVkXCI+6K+l5p2/5Z2X5pqC5pyq55Sf5oiQ44CCPC9kaXY+PC8jaWY+PC9kaXY+In0="), java.nio.charset.StandardCharsets.UTF_8));
        reader.published.put("con_01_redlight", new String(java.util.Base64.getDecoder().decode("eyJjb21wb25lbnRDb2RlIjoiY29uXzAxX3JlZGxpZ2h0IiwiY2F0ZWdvcnkiOiJidXNpbmVzcyIsImNvbnRhaW5lciI6ZmFsc2UsInByb3BzU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJyZXF1aXJlZCI6W10sInByb3BlcnRpZXMiOnsidGl0bGUiOnsidHlwZSI6InN0cmluZyIsInRpdGxlIjoi5Y2h54mH5qCH6aKYIiwiZGVmYXVsdCI6IuaguOW/g+e7k+iuuiIsIm1heExlbmd0aCI6MzB9fX0sInN0eWxlU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJwcm9wZXJ0aWVzIjp7InRvbmUiOnsiZW51bSI6WyJkZWZhdWx0IiwicHJpbWFyeSIsIndhcm4iLCJzdWNjZXNzIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLoibLosIMiLCJkZWZhdWx0IjoiZGVmYXVsdCJ9LCJ3aWR0aCI6eyJlbnVtIjpbIm5vcm1hbCIsIndpZGUiLCJmdWxsIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLlrr3luqYiLCJkZWZhdWx0Ijoibm9ybWFsIn19fSwiZGF0YVNjaGVtYSI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJzdW1tYXJ5Ijp7InR5cGUiOiJzdHJpbmcifSwid2FybmluZyI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJzdWJqZWN0Ijp7InR5cGUiOiJzdHJpbmcifX19LCJjb25jbHVzaW9uIjp7InR5cGUiOiJzdHJpbmcifSwid2FybmluZ0xpbmUiOnsidHlwZSI6InN0cmluZyJ9LCJhZGFwdGFiaWxpdHkiOnsidHlwZSI6Im9iamVjdCIsInByb3BlcnRpZXMiOnsibGFiZWwiOnsidHlwZSI6InN0cmluZyJ9LCJ0cmVuZCI6eyJ0eXBlIjoic3RyaW5nIn0sInN0YXR1cyI6eyJlbnVtIjpbInN1Y2Nlc3MiLCJ3YXJuaW5nIiwiZGFuZ2VyIl0sInR5cGUiOiJlbnVtIn19fX19LCJ0ZW1wbGF0ZSI6IjwjYXNzaWduIHRvbmU9KHN0eWxlLnRvbmUhJ2RlZmF1bHQnKT48I2Fzc2lnbiBsaWdodENvbG9yPScjOTRhM2I4Jz48I2lmIGRhdGE/PyAmJiBkYXRhLmFkYXB0YWJpbGl0eT8/PjwjYXNzaWduIHN0PShkYXRhLmFkYXB0YWJpbGl0eS5zdGF0dXMpIScnPjwjaWYgc3Q9PSdzdWNjZXNzJz48I2Fzc2lnbiB0b25lPSdzdWNjZXNzJz48I2Fzc2lnbiBsaWdodENvbG9yPScjMTZhMzRhJz48I2Vsc2VpZiBzdD09J3dhcm5pbmcnPjwjYXNzaWduIHRvbmU9J3dhcm4nPjwjYXNzaWduIGxpZ2h0Q29sb3I9JyNkOTc3MDYnPjwjZWxzZWlmIHN0PT0nZGFuZ2VyJz48I2Fzc2lnbiB0b25lPSd3YXJuJz48I2Fzc2lnbiBsaWdodENvbG9yPScjZGMyNjI2Jz48I2Vsc2VpZiBkYXRhLmFkYXB0YWJpbGl0eS5sZXZlbD8/PjwjaWYgZGF0YS5hZGFwdGFiaWxpdHkubGV2ZWw9PSdHUkVFTic+PCNhc3NpZ24gdG9uZT0nc3VjY2Vzcyc+PCNhc3NpZ24gbGlnaHRDb2xvcj0nIzE2YTM0YSc+PCNlbHNlaWYgZGF0YS5hZGFwdGFiaWxpdHkubGV2ZWw9PSdZRUxMT1cnPjwjYXNzaWduIHRvbmU9J3dhcm4nPjwjYXNzaWduIGxpZ2h0Q29sb3I9JyNkOTc3MDYnPjwjZWxzZWlmIGRhdGEuYWRhcHRhYmlsaXR5LmxldmVsPT0nUkVEJz48I2Fzc2lnbiB0b25lPSd3YXJuJz48I2Fzc2lnbiBsaWdodENvbG9yPScjZGMyNjI2Jz48LyNpZj48LyNpZj48LyNpZj48ZGl2IGNsYXNzPVwiYXRiLWNhcmQgYXRiLWNhcmQtLWFnZW50IGF0Yi10b25lLS0ke3RvbmV9IGF0Yi13aWR0aC0tJHsoc3R5bGUud2lkdGghJ25vcm1hbCcpfVwiPjxoMyBjbGFzcz1cImF0Yi1jYXJkX190aXRsZVwiPiR7cHJvcHMudGl0bGUhJ+aguOW/g+e7k+iuuid9PC9oMz48I2lmIGRhdGE/Pz48I2lmIGRhdGEuYWRhcHRhYmlsaXR5Pz8+PGRpdiBjbGFzcz1cImF0Yi1saWdodC1yb3dcIj48c3BhbiBjbGFzcz1cImF0Yi1saWdodFwiIHN0eWxlPVwiYmFja2dyb3VuZDoke2xpZ2h0Q29sb3J9XCI+PC9zcGFuPjxzcGFuPumAguW6lOaMh+aVsO+8miR7KGRhdGEuYWRhcHRhYmlsaXR5LmxhYmVsKSEn5b6F55Sf5oiQJ308L3NwYW4+PC9kaXY+PCNpZiBkYXRhLmFkYXB0YWJpbGl0eS50cmVuZD8/PjxkaXYgY2xhc3M9XCJhdGItbGlnaHQtdHJlbmRcIj4ke2RhdGEuYWRhcHRhYmlsaXR5LnRyZW5kfTwvZGl2PjwvI2lmPjwvI2lmPjwjaWYgZGF0YS5zdW1tYXJ5Pz8+PGRpdiBjbGFzcz1cImF0Yi1jYXJkX19ib2R5XCI+JHtkYXRhLnN1bW1hcnl9PC9kaXY+PC8jaWY+PCNpZiBkYXRhLndhcm5pbmc/PyAmJiBkYXRhLndhcm5pbmcuc3ViamVjdD8/PjxkaXYgY2xhc3M9XCJhdGItd2FybmluZ1wiPjxzdHJvbmc+5pyA6ZyA5YWz5rOo77yaPC9zdHJvbmc+JHtkYXRhLndhcm5pbmcuc3ViamVjdH08L2Rpdj48LyNpZj48I2lmIGRhdGEuY29uY2x1c2lvbj8/ICYmIGRhdGEuY29uY2x1c2lvbj9oYXNfY29udGVudD48ZGl2IGNsYXNzPVwiYXRiLWNhcmRfX2JvZHlcIj48c3Ryb25nPuS4gOWPpeivnee7k+iuuu+8mjwvc3Ryb25nPiR7ZGF0YS5jb25jbHVzaW9ufTwvZGl2PjwvI2lmPjwjaWYgZGF0YS53YXJuaW5nTGluZT8/ICYmIGRhdGEud2FybmluZ0xpbmU/aGFzX2NvbnRlbnQ+PGRpdiBjbGFzcz1cImF0Yi13YXJuaW5nXCI+PHN0cm9uZz7lupTlr7nvvJo8L3N0cm9uZz4ke2RhdGEud2FybmluZ0xpbmV9PC9kaXY+PC8jaWY+PCNlbHNlPjxkaXYgY2xhc3M9XCJhdGItZGVncmFkZWRcIj7or6Xmnb/lnZfmmoLmnKrnlJ/miJDjgII8L2Rpdj48LyNpZj48L2Rpdj4ifQ=="), java.nio.charset.StandardCharsets.UTF_8));
        reader.published.put("act_01_weekplan", new String(java.util.Base64.getDecoder().decode("eyJjb21wb25lbnRDb2RlIjoiYWN0XzAxX3dlZWtwbGFuIiwiY2F0ZWdvcnkiOiJidXNpbmVzcyIsImNvbnRhaW5lciI6ZmFsc2UsInByb3BzU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJyZXF1aXJlZCI6W10sInByb3BlcnRpZXMiOnsidGl0bGUiOnsidHlwZSI6InN0cmluZyIsInRpdGxlIjoi5Y2h54mH5qCH6aKYIiwiZGVmYXVsdCI6IuS4gOW8oOiDveaJp+ihjOeahOWRqOihqCIsIm1heExlbmd0aCI6MzB9fX0sInN0eWxlU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJwcm9wZXJ0aWVzIjp7InRvbmUiOnsiZW51bSI6WyJkZWZhdWx0IiwicHJpbWFyeSIsIndhcm4iLCJzdWNjZXNzIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLoibLosIMiLCJkZWZhdWx0IjoiZGVmYXVsdCJ9LCJ3aWR0aCI6eyJlbnVtIjpbIm5vcm1hbCIsIndpZGUiLCJmdWxsIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLlrr3luqYiLCJkZWZhdWx0Ijoibm9ybWFsIn19fSwiZGF0YVNjaGVtYSI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJ3ZWVrUGxhbiI6eyJ0eXBlIjoiYXJyYXkiLCJpdGVtcyI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJub3RlIjp7InR5cGUiOiJzdHJpbmcifSwicGxhbiI6eyJ0eXBlIjoic3RyaW5nIn0sInRpbWUiOnsidHlwZSI6InN0cmluZyJ9fX19LCJ3ZWVrUGxhbk5vdGUiOnsidHlwZSI6InN0cmluZyJ9fX0sInRlbXBsYXRlIjoiPGRpdiBjbGFzcz1cImF0Yi1jYXJkIGF0Yi1jYXJkLS1hZ2VudCBhdGItdG9uZS0tJHsoc3R5bGUudG9uZSEnZGVmYXVsdCcpfSBhdGItd2lkdGgtLSR7KHN0eWxlLndpZHRoISd3aWRlJyl9XCI+PGgzIGNsYXNzPVwiYXRiLWNhcmRfX3RpdGxlXCI+JHtwcm9wcy50aXRsZSEn5LiA5byg6IO95omn6KGM55qE5ZGo6KGoJ308L2gzPjwjaWYgZGF0YT8/ICYmIGRhdGEud2Vla1BsYW4/PyAmJiBkYXRhLndlZWtQbGFuP2hhc19jb250ZW50Pjx0YWJsZSBjbGFzcz1cImF0Yi10YWJsZVwiPjx0Ym9keT48I2xpc3QgZGF0YS53ZWVrUGxhbiBhcyB3az48dHI+PHRkIGNsYXNzPVwiYXRiLXdrX190aW1lXCI+JHsod2sudGltZSkhJyd9PC90ZD48dGQ+JHsod2sucGxhbikhJyd9PCNpZiB3ay5ub3RlPz8+PGRpdiBjbGFzcz1cImF0Yi13a19fbm90ZVwiPiR7d2subm90ZX08L2Rpdj48LyNpZj48L3RkPjwvdHI+PC8jbGlzdD48L3Rib2R5PjwvdGFibGU+PCNlbHNlPjxkaXYgY2xhc3M9XCJhdGItZGVncmFkZWRcIj7lkajorqHliJLooajmmoLmnKrnlJ/miJDjgII8L2Rpdj48LyNpZj48I2lmIGRhdGEud2Vla1BsYW5Ob3RlPz8gJiYgZGF0YS53ZWVrUGxhbk5vdGU/aGFzX2NvbnRlbnQ+PGRpdiBjbGFzcz1cImF0Yi1jYXJkX19ib2R5XCI+PHN0cm9uZz7mnKzlkajmgLvor7TvvJo8L3N0cm9uZz4ke2RhdGEud2Vla1BsYW5Ob3RlfTwvZGl2PjwvI2lmPjwvZGl2PiJ9"), java.nio.charset.StandardCharsets.UTF_8));
        reader.published.put("com_04_action_card", new String(java.util.Base64.getDecoder().decode("eyJjb21wb25lbnRDb2RlIjoiY29tXzA0X2FjdGlvbl9jYXJkIiwiY2F0ZWdvcnkiOiJidXNpbmVzcyIsImNvbnRhaW5lciI6ZmFsc2UsInByb3BzU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJyZXF1aXJlZCI6W10sInByb3BlcnRpZXMiOnsidGl0bGUiOnsidHlwZSI6InN0cmluZyIsInRpdGxlIjoi5Y2h54mH5qCH6aKYIiwiZGVmYXVsdCI6IuacrOWRqOihjOWKqCIsIm1heExlbmd0aCI6MzB9fX0sInN0eWxlU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJwcm9wZXJ0aWVzIjp7InRvbmUiOnsiZW51bSI6WyJkZWZhdWx0IiwicHJpbWFyeSIsIndhcm4iLCJzdWNjZXNzIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLoibLosIMiLCJkZWZhdWx0IjoiZGVmYXVsdCJ9LCJ3aWR0aCI6eyJlbnVtIjpbIm5vcm1hbCIsIndpZGUiLCJmdWxsIl0sInR5cGUiOiJlbnVtIiwidGl0bGUiOiLlrr3luqYiLCJkZWZhdWx0Ijoibm9ybWFsIn19fSwiZGF0YVNjaGVtYSI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJoYWJpdCI6eyJ0eXBlIjoib2JqZWN0IiwicHJvcGVydGllcyI6eyJpdGVtIjp7InR5cGUiOiJzdHJpbmcifSwidGl0bGUiOnsidHlwZSI6InN0cmluZyJ9fX0sImFjdGlvbnMiOnsidHlwZSI6ImFycmF5IiwiaXRlbXMiOnsidHlwZSI6Im9iamVjdCIsInByb3BlcnRpZXMiOnsid2hvIjp7InR5cGUiOiJzdHJpbmcifSwid2hlbiI6eyJ0eXBlIjoic3RyaW5nIn0sIml0ZW1zIjp7InR5cGUiOiJhcnJheSIsIml0ZW1zIjp7InR5cGUiOiJzdHJpbmcifX0sInRpdGxlIjp7InR5cGUiOiJzdHJpbmcifX19fSwiaGFiaXROb3RlIjp7InR5cGUiOiJzdHJpbmcifSwiYWN0aW9uc05vdGUiOnsidHlwZSI6InN0cmluZyJ9fX0sInRlbXBsYXRlIjoiPGRpdiBjbGFzcz1cImF0Yi1jYXJkIGF0Yi1jYXJkLS1hZ2VudCBhdGItdG9uZS0tJHsoc3R5bGUudG9uZSEnZGVmYXVsdCcpfSBhdGItd2lkdGgtLSR7KHN0eWxlLndpZHRoISdub3JtYWwnKX1cIj48aDMgY2xhc3M9XCJhdGItY2FyZF9fdGl0bGVcIj4ke3Byb3BzLnRpdGxlISfmnKzlkajooYzliqgnfTwvaDM+PCNpZiBkYXRhPz8+PCNpZiBkYXRhLmFjdGlvbnM/PyAmJiBkYXRhLmFjdGlvbnM/aGFzX2NvbnRlbnQ+PCNsaXN0IGRhdGEuYWN0aW9ucyBhcyBhYz48ZGl2IGNsYXNzPVwiYXRiLWFjdGlvblwiPjxkaXYgY2xhc3M9XCJhdGItYWN0aW9uX190aXRsZVwiPiR7KGFjLnRpdGxlKSEnJ308L2Rpdj48I2lmIGFjLndobz8/PjxkaXYgY2xhc3M9XCJhdGItYWN0aW9uX19tZXRhXCI+PHNwYW4gY2xhc3M9XCJhdGItYWN0aW9uX19rXCI+5omn6KGM5Lq6PC9zcGFuPiR7YWMud2hvfTwvZGl2PjwvI2lmPjwjaWYgYWMud2hlbj8/PjxkaXYgY2xhc3M9XCJhdGItYWN0aW9uX19tZXRhXCI+PHNwYW4gY2xhc3M9XCJhdGItYWN0aW9uX19rXCI+5pe26Ze0PC9zcGFuPiR7YWMud2hlbn08L2Rpdj48LyNpZj48I2lmIGFjLml0ZW1zPz8gJiYgYWMuaXRlbXM/aGFzX2NvbnRlbnQ+PHVsIGNsYXNzPVwiYXRiLWFjdGlvbl9faXRlbXNcIj48I2xpc3QgYWMuaXRlbXMgYXMgaXQ+PGxpPiR7aXR9PC9saT48LyNsaXN0PjwvdWw+PC8jaWY+PC9kaXY+PC8jbGlzdD48I2Vsc2U+PGRpdiBjbGFzcz1cImF0Yi1kZWdyYWRlZFwiPuihjOWKqOa4heWNleaaguacqueUn+aIkOOAgjwvZGl2PjwvI2lmPjwjaWYgZGF0YS5oYWJpdD8/ICYmIGRhdGEuaGFiaXQuaXRlbT8/PjxkaXYgY2xhc3M9XCJhdGItaGFiaXRcIj48I2lmIGRhdGEuaGFiaXQudGl0bGU/Pz48ZGl2IGNsYXNzPVwiYXRiLWhhYml0X190aXRsZVwiPiR7ZGF0YS5oYWJpdC50aXRsZX08L2Rpdj48LyNpZj48ZGl2IGNsYXNzPVwiYXRiLWhhYml0X19pdGVtXCI+JHtkYXRhLmhhYml0Lml0ZW19PC9kaXY+PC9kaXY+PC8jaWY+PCNpZiBkYXRhLmFjdGlvbnNOb3RlPz8gJiYgZGF0YS5hY3Rpb25zTm90ZT9oYXNfY29udGVudD48ZGl2IGNsYXNzPVwiYXRiLWFjdGlvbl9fbWV0YVwiPjxzcGFuIGNsYXNzPVwiYXRiLWFjdGlvbl9fa1wiPuePreS4u+S7u+aPkOmGkjwvc3Bhbj4ke2RhdGEuYWN0aW9uc05vdGV9PC9kaXY+PC8jaWY+PCNpZiBkYXRhLmhhYml0Tm90ZT8/ICYmIGRhdGEuaGFiaXROb3RlP2hhc19jb250ZW50PjxkaXYgY2xhc3M9XCJhdGItYWN0aW9uX19tZXRhXCI+PHNwYW4gY2xhc3M9XCJhdGItYWN0aW9uX19rXCI+5Lmg5oOv5byV5a+8PC9zcGFuPiR7ZGF0YS5oYWJpdE5vdGV9PC9kaXY+PC8jaWY+PCNlbHNlPjxkaXYgY2xhc3M9XCJhdGItZGVncmFkZWRcIj7or6Xmnb/lnZfmmoLmnKrnlJ/miJDjgII8L2Rpdj48LyNpZj48L2Rpdj4ifQ=="), java.nio.charset.StandardCharsets.UTF_8));
        reader.published.put("com_05_next_guide", new String(java.util.Base64.getDecoder().decode("eyJjb21wb25lbnRDb2RlIjoiY29tXzA1X25leHRfZ3VpZGUiLCJjYXRlZ29yeSI6ImJ1c2luZXNzIiwiY29udGFpbmVyIjpmYWxzZSwicHJvcHNTY2hlbWEiOnsidHlwZSI6Im9iamVjdCIsInJlcXVpcmVkIjpbXSwicHJvcGVydGllcyI6eyJ0aXRsZSI6eyJ0eXBlIjoic3RyaW5nIiwidGl0bGUiOiLljaHniYfmoIfpopgiLCJkZWZhdWx0Ijoi5LiL5LiA5q2lIiwibWF4TGVuZ3RoIjozMH19fSwic3R5bGVTY2hlbWEiOnsidHlwZSI6Im9iamVjdCIsInByb3BlcnRpZXMiOnsidG9uZSI6eyJlbnVtIjpbImRlZmF1bHQiLCJwcmltYXJ5Iiwid2FybiIsInN1Y2Nlc3MiXSwidHlwZSI6ImVudW0iLCJ0aXRsZSI6IuiJsuiwgyIsImRlZmF1bHQiOiJkZWZhdWx0In0sIndpZHRoIjp7ImVudW0iOlsibm9ybWFsIiwid2lkZSIsImZ1bGwiXSwidHlwZSI6ImVudW0iLCJ0aXRsZSI6IuWuveW6piIsImRlZmF1bHQiOiJub3JtYWwifX19LCJkYXRhU2NoZW1hIjp7InR5cGUiOiJvYmplY3QiLCJwcm9wZXJ0aWVzIjp7Im5leHQiOnsidHlwZSI6ImFycmF5IiwiaXRlbXMiOnsidHlwZSI6Im9iamVjdCIsInByb3BlcnRpZXMiOnsiZGVzYyI6eyJ0eXBlIjoic3RyaW5nIn0sInByaWNlIjp7InR5cGUiOiJzdHJpbmcifSwicHJvZHVjdCI6eyJ0eXBlIjoic3RyaW5nIn0sInJlbGF0aW9uIjp7InR5cGUiOiJzdHJpbmcifX19fSwibmV4dEd1aWRlIjp7InR5cGUiOiJzdHJpbmcifX19LCJ0ZW1wbGF0ZSI6IjxkaXYgY2xhc3M9XCJhdGItY2FyZCBhdGItY2FyZC0tYWdlbnQgYXRiLXRvbmUtLSR7KHN0eWxlLnRvbmUhJ3ByaW1hcnknKX0gYXRiLXdpZHRoLS0keyhzdHlsZS53aWR0aCEnbm9ybWFsJyl9XCI+PGgzIGNsYXNzPVwiYXRiLWNhcmRfX3RpdGxlXCI+JHtwcm9wcy50aXRsZSEn5LiL5LiA5q2lJ308L2gzPjwjaWYgZGF0YT8/ICYmIGRhdGEubmV4dD8/ICYmIGRhdGEubmV4dD9oYXNfY29udGVudD48I2xpc3QgZGF0YS5uZXh0IGFzIG54PjxkaXYgY2xhc3M9XCJhdGItbmV4dFwiPjxkaXYgY2xhc3M9XCJhdGItbmV4dF9faGVhZFwiPjxiPiR7KG54LnByb2R1Y3QpIScnfTwvYj48I2lmIG54LnByaWNlPz8+PHNwYW4gY2xhc3M9XCJhdGItcGlsbFwiPiR7bngucHJpY2V9PC9zcGFuPjwvI2lmPjwvZGl2PjwjaWYgbnguZGVzYz8/PjxkaXYgY2xhc3M9XCJhdGItbmV4dF9fZGVzY1wiPiR7bnguZGVzY308L2Rpdj48LyNpZj48I2lmIG54LnJlbGF0aW9uPz8+PGRpdiBjbGFzcz1cImF0Yi1uZXh0X19yZWxcIj4ke254LnJlbGF0aW9ufTwvZGl2PjwvI2lmPjwvZGl2PjwvI2xpc3Q+PCNlbHNlPjxkaXYgY2xhc3M9XCJhdGItZGVncmFkZWRcIj7mmoLml6DmjqjojZDjgII8L2Rpdj48LyNpZj48I2lmIGRhdGEubmV4dEd1aWRlPz8gJiYgZGF0YS5uZXh0R3VpZGU/aGFzX2NvbnRlbnQ+PGRpdiBjbGFzcz1cImF0Yi1uZXh0X19kZXNjXCI+PHN0cm9uZz7kuIvkuIDmraXvvJo8L3N0cm9uZz4ke2RhdGEubmV4dEd1aWRlfTwvZGl2PjwvI2lmPjwvZGl2PiJ9"), java.nio.charset.StandardCharsets.UTF_8));
        TemplateRenderer tr = new TemplateRenderer();
        ReportProperties props = new ReportProperties();
        props.setDevMode(true);
        Field f = TemplateRenderer.class.getDeclaredField("reportProperties");
        f.setAccessible(true);
        f.set(tr, props);
        tr.init();
        FreemarkerComponentRenderer fm = new FreemarkerComponentRenderer(tr);
        RendererRegistry registry = new RendererRegistry(List.of(fm, new SvgChartRenderer(), new SvgLineChartRenderer()));
        service = new BuilderRenderService(reader, registry, null);
    }

    /** 模拟编排器 ai map：xqzd_d1_report 分析+结构硬数据 / AG-02 班主任文案 / AG-04 结论撰写员文案 */
    private static Map<String, Object> aiMap() {
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("xqzd_d1_report", Map.of(
                "summary", "整体状态稳中有升",
                "diagnosis", "六科呈稳定型，主科带动明显",
                "adaptability", Map.of("score", 86, "status", "success", "label", "绿灯", "trend", "稳步上升"),
                "warning", Map.of("subject", "化学", "text", "化学是当前最需补强的科目"),
                "portraits", List.of(
                        Map.of("subject", "数学", "tier", "T2", "title", "潜力上分型", "quick", "压轴题专项", "shine", "计算准确"),
                        Map.of("subject", "化学", "tier", "T5", "title", "待夯实型", "quick", "错题回炉", "shine", "实验兴趣浓")),
                "weekPlan", List.of(Map.of("time", "周一至周三", "plan", "数学压轴题专项", "note", "限时40分钟")),
                "actions", List.of(Map.of("title", "跟老师沟通错题本用法", "who", "学生/家长", "when", "周一", "items", List.of("整理错题10题"))),
                "habit", Map.of("title", "每天15分钟错题复盘", "who", "学生", "when", "每日21:00", "item", "固定21:00前打卡"),
                "next", List.of(Map.of("product", "二诊后动态追踪报告", "price", "19 元/次", "relation", "下一阶段预测", "desc", "跟进变化"))));
        ai.put("ag_02_class_teacher", Map.of(
                "portraitComments", List.of(
                        Map.of("subject", "数学", "comment", "课堂专注度高，周末保持两套压轴限时即可"),
                        Map.of("subject", "化学", "comment", "最近作业订本率下滑，家长可陪做一次实验回顾")),
                "weekPlanNote", "本周以数学压轴为主轴，化学错题穿插在碎片时间",
                "actionsNote", "行动清单前两天家长陪同，之后放手让学生自查",
                "habitNote", "打卡不要追求完美，连续3天就算达成"));
        ai.put("ag_04_conclusion_writer", Map.of(
                "conclusion", "总评86分绿灯，数学是当前性价比最高的突破口",
                "warningLine", "化学错题未消化，本周先回炉再刷新题",
                "soWhat", "结构稳、短板清楚",
                "nextGuide", "先做二诊追踪，再看选科沙盘"));
        return ai;
    }

    private static String render(Map<String, Object> ai) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("student", Map.of("name", "测试学生"));
        BuilderRenderService.RenderResult r = service.render(TREE, new RenderContext(data, ai));
        return r.html();
    }

    @Test
    void roleCopyRendersAlongsideHardData() {
        String html = render(aiMap());
        assertTrue(html.contains("班主任点评"), "int_02 应渲染班主任点评行");
        assertTrue(html.contains("课堂专注度高"), "AG-02 数学点评应出现");
        assertTrue(html.contains("T2"), "硬数据 tier 不应被 AG-02 portraitComments 覆盖");
        assertTrue(html.contains("压轴题专项"), "硬数据 quick 不应被覆盖");
        assertTrue(html.contains("本周总说"), "act_01 应渲染本周总说");
        assertTrue(html.contains("碎片时间"), "AG-02 weekPlanNote 应出现");
        assertTrue(html.contains("班主任提醒"), "com_04 应渲染班主任提醒");
        assertTrue(html.contains("习惯引导"), "com_04 应渲染习惯引导");
        assertTrue(html.contains("一句话结论"), "con_01 应渲染一句话结论");
        assertTrue(html.contains("性价比最高的突破口"), "AG-04 conclusion 应出现");
        assertTrue(html.contains("适应指数"), "硬数据 adaptability 灯态行保留");
        assertTrue(html.contains("应对："), "con_01 应渲染应对行");
        assertTrue(html.contains("先做二诊追踪"), "com_05 应渲染下一步引导");
        assertFalse(html.contains("__AGENT_DEGRADED__"), "降级标记不得出现在 HTML");
    }

    @Test
    void degradedRoleAgentsFallBackToLegacyRender() {
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("xqzd_d1_report", aiMap().get("xqzd_d1_report"));
        ai.put("ag_02_class_teacher", GenericAgentOrchestrator.DEGRADED_MARKER);
        ai.put("ag_04_conclusion_writer", GenericAgentOrchestrator.DEGRADED_MARKER);
        String html = render(ai);
        assertTrue(html.contains("T2"));
        assertTrue(html.contains("适应指数"));
        assertFalse(html.contains("班主任点评"));
        assertFalse(html.contains("一句话结论"));
        assertFalse(html.contains("本周总说"));
        assertFalse(html.contains("班主任提醒"));
        assertFalse(html.contains("下一步："));
        assertFalse(html.contains("__AGENT_DEGRADED__"));
    }
}
