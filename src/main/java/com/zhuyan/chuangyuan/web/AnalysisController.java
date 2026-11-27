package com.zhuyan.chuangyuan.web;

import com.zhuyan.chuangyuan.model.TaskRecord;
import com.zhuyan.chuangyuan.service.AnalysisService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 体检接口：提交任务 + 轮询结果。
 */
@RestController
@RequestMapping("/api")
public class AnalysisController {

    private final AnalysisService service;

    public AnalysisController(AnalysisService service) {
        this.service = service;
    }

    @PostMapping("/analyze")
    public Map<String, String> analyze(@RequestBody Map<String, String> body) {
        String url = body == null ? null : body.get("repoUrl");
        String taskId = service.submit(url);
        return Map.of("taskId", taskId);
    }

    @GetMapping("/tasks/{id}")
    public ResponseEntity<?> task(@PathVariable String id) {
        TaskRecord task = service.get(id);
        if (task == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "任务不存在：" + id));
        }
        return ResponseEntity.ok(task);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
