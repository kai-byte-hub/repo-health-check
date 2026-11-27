package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Windows 专用脚本识别：.bat / .cmd / .ps1 / .vbs。
 * 存在即提示跨平台接入风险（Linux/macOS/容器环境无法直接执行）。
 */
@Component
public class WindowsScriptRule implements AnalysisRule {

    private static final Set<String> WIN_EXTS = Set.of("bat", "cmd", "ps1", "vbs");

    @Override
    public String id() {
        return "windows-script";
    }

    @Override
    public String name() {
        return "Windows 专用脚本";
    }

    @Override
    public Category category() {
        return Category.PORTABILITY;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        for (RepoFile f : snap.getFiles()) {
            if (WIN_EXTS.contains(f.ext())) {
                out.add(new Finding(id(), name(), Category.PORTABILITY, Severity.MINOR, f.path(), null, null,
                        "Windows 专用脚本：" + f.path() + "（Linux/macOS/容器环境无法直接执行）",
                        "提供跨平台等价脚本（.sh / Makefile / npm scripts），或在 README 说明替代命令", 3));
            }
        }
        return out;
    }
}
