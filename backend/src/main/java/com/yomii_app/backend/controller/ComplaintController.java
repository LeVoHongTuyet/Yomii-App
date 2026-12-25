package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.TopupComplaint;
import com.yomii_app.backend.payment.ComplaintService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

// GA16: xử lý khiếu nại nạp xu
@Controller
public class ComplaintController {
    private final ComplaintService complaints;

    public ComplaintController(ComplaintService complaints) {
        this.complaints = complaints;
    }

    @GetMapping({"/admin/complaints", "/admin/complaints.html"})
    public String list(@RequestParam(defaultValue = "OPEN") String status, Model model) {
        if (!List.of("OPEN", "APPROVED", "REJECTED", "ALL").contains(status)) status = "OPEN";
        model.addAttribute("status", status);
        model.addAttribute("complaints", complaints.list(status));
        model.addAttribute("openCount", complaints.openCount());
        return "admin/complaints";
    }

    @PostMapping("/admin/complaints/{id}/resolve")
    public String approve(@PathVariable Long id, @RequestParam(required = false) String reason, Principal principal,
                          RedirectAttributes redirect) {
        try {
            TopupComplaint c = complaints.approve(id, reason, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã cộng " + c.getTransaction().getCoins() + " xu cho "
                    + c.getUsername() + " (giao dịch " + c.getTransaction().getTxnRef() + ").");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/complaints";
    }

    @PostMapping("/admin/complaints/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(required = false) String reason, Principal principal,
                         RedirectAttributes redirect) {
        try {
            TopupComplaint c = complaints.reject(id, reason, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã từ chối khiếu nại của " + c.getUsername() + ".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/complaints";
    }
}
