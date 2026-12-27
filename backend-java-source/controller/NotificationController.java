package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.entity.User;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.NotificationService;
import com.vehicle.servicecenter.service.ReminderService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final ReminderService reminderService;
    private final SecurityService securityService;

    public NotificationController(NotificationService notificationService,
                                  ReminderService reminderService,
                                  SecurityService securityService) {
        this.notificationService = notificationService;
        this.reminderService = reminderService;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        User user = securityService.getCurrentUser();
        model.addAttribute("notifications", notificationService.getUserNotifications(user.getId(), PageRequest.of(page, 20)));
        model.addAttribute("emailConfigured", notificationService.isEmailConfigured());
        if (securityService.isCustomer()) {
            model.addAttribute("reminders", reminderService.getCustomerReminders(securityService.getCurrentCustomer().getId()));
        } else if (securityService.isAdmin()) {
            model.addAttribute("reminders", reminderService.getAllReminders());
        }
        return "notifications/list";
    }

    @PostMapping("/{id}/read")
    public String markRead(@PathVariable Long id, RedirectAttributes ra) {
        notificationService.markAsRead(id, securityService.getCurrentUser().getId());
        ra.addFlashAttribute("successMessage", "Notification marked as read.");
        return "redirect:/notifications";
    }

    @PostMapping("/read-all")
    public String markAllRead(RedirectAttributes ra) {
        notificationService.markAllAsRead(securityService.getCurrentUser().getId());
        ra.addFlashAttribute("successMessage", "All notifications marked as read.");
        return "redirect:/notifications";
    }

    @PostMapping("/reminders/{id}/dismiss")
    public String dismissReminder(@PathVariable Long id, RedirectAttributes ra) {
        if (securityService.isMechanic()) {
            throw new org.springframework.security.access.AccessDeniedException("Mechanics cannot dismiss customer reminders.");
        }
        Long customerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
        reminderService.dismissReminder(id, customerId);
        ra.addFlashAttribute("successMessage", "Reminder dismissed.");
        return "redirect:/notifications";
    }
}
