package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoSnapshot;

import java.util.List;

/**
 * 分析规则接口：每条规则负责一个检测点，输出若干 Finding。
 */
public interface AnalysisRule {

    String id();

    String name();

    Category category();

    List<Finding> check(RepoSnapshot snap);
}
