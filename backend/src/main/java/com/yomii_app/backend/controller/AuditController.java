package com.yomii_app.backend.controller;

import com.yomii_app.backend.repository.AuditLogRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

// Trang Nhật ký thao tác (GA6), chỉ quản trị viên xem
@Controller
public class AuditController {
    private final AuditLogRepository logs;

    public AuditController(AuditLogRepository logs) {
        this.logs = logs;
    }

    @GetMapping({"/admin/audit", "/admin/audit.html"})
    public String list(Model model) {
        model.addAttribute("logs", logs.findTop500ByOrderByCreateAtDescIdDesc());
        return "admin/audit";
    }
}
