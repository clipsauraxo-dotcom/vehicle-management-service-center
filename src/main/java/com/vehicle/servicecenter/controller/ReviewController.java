package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.entity.CustomerReview;
import com.vehicle.servicecenter.entity.User;
import com.vehicle.servicecenter.repository.CustomerReviewRepository;
import com.vehicle.servicecenter.repository.ServiceCategoryRepository;
import com.vehicle.servicecenter.repository.ServiceJobRepository;
import com.vehicle.servicecenter.security.SecurityService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/reviews")
public class ReviewController {

    private final CustomerReviewRepository reviewRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final ServiceJobRepository serviceJobRepository;
    private final SecurityService securityService;

    public ReviewController(CustomerReviewRepository reviewRepository,
                            ServiceCategoryRepository categoryRepository,
                            ServiceJobRepository serviceJobRepository,
                            SecurityService securityService) {
        this.reviewRepository = reviewRepository;
        this.categoryRepository = categoryRepository;
        this.serviceJobRepository = serviceJobRepository;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long categoryId, Model model) {
        List<CustomerReview> reviews = categoryId != null
                ? reviewRepository.findByServiceCategory_IdOrderByCreatedAtDesc(categoryId)
                : reviewRepository.findAllByOrderByCreatedAtDesc();

        long totalAll = reviewRepository.count();
        Double avg = reviewRepository.findAverageRating();
        Map<Integer, Long> starCounts = new LinkedHashMap<>();
        Map<Integer, Integer> starPercents = new LinkedHashMap<>();
        for (int s = 5; s >= 1; s--) {
            long c = reviewRepository.countByRating(s);
            starCounts.put(s, c);
            starPercents.put(s, totalAll > 0 ? (int) Math.round((c * 100.0) / totalAll) : 0);
        }

        model.addAttribute("reviews", reviews);
        model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("totalAll", totalAll);
        model.addAttribute("avgRating", avg != null && avg > 0 ? Math.round(avg * 10.0) / 10.0 : 0.0);
        model.addAttribute("starCounts", starCounts);
        model.addAttribute("starPercents", starPercents);
        return "reviews/index";
    }

    @PostMapping
    public String submit(@RequestParam Integer rating,
                         @RequestParam String title,
                         @RequestParam String comment,
                         @RequestParam(required = false) String vehicleModel,
                         @RequestParam(required = false) Long serviceCategoryId,
                         RedirectAttributes ra) {
        String cleanTitle = title != null ? title.trim() : "";
        String cleanComment = comment != null ? comment.trim() : "";
        if (cleanTitle.isEmpty() || cleanComment.isEmpty()) {
            ra.addFlashAttribute("errorMessage", "Review headline and comments cannot be empty.");
            return "redirect:/reviews";
        }
        User user = securityService.getCurrentUser();
        CustomerReview review = new CustomerReview();
        review.setUser(user);
        review.setReviewerName(user.getFullName());
        review.setVehicleModel(vehicleModel != null && !vehicleModel.isBlank() ? vehicleModel.trim() : null);
        review.setRating(rating != null ? Math.max(1, Math.min(5, rating)) : 5);
        review.setTitle(cleanTitle);
        review.setComment(cleanComment);
        // Mark as Verified only if the customer actually has a recorded service job
        boolean hasServiceHistory = securityService.getCurrentCustomerOptional()
                .map(c -> serviceJobRepository.countByCustomer_Id(c.getId()) > 0)
                .orElse(false);
        review.setVerified(hasServiceHistory);
        if (serviceCategoryId != null) {
            categoryRepository.findById(serviceCategoryId).ifPresent(review::setServiceCategory);
        }
        reviewRepository.save(review);
        ra.addFlashAttribute("successMessage", hasServiceHistory
                ? "Thank you! Your verified review has been published."
                : "Thank you! Your review has been published.");
        return "redirect:/reviews";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        if (reviewRepository.existsById(id)) {
            reviewRepository.deleteById(id);
            ra.addFlashAttribute("successMessage", "Review removed.");
        } else {
            ra.addFlashAttribute("errorMessage", "Review not found.");
        }
        return "redirect:/reviews";
    }
}
