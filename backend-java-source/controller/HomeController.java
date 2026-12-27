package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.SettingService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class HomeController {

    private final ServiceCategoryRepository categoryRepository;
    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final MechanicRepository mechanicRepository;
    private final CustomerReviewRepository reviewRepository;
    private final ServiceContractorRepository contractorRepository;
    private final SettingService settingService;

    public HomeController(ServiceCategoryRepository categoryRepository,
                          CustomerRepository customerRepository,
                          VehicleRepository vehicleRepository,
                          MechanicRepository mechanicRepository,
                          CustomerReviewRepository reviewRepository,
                          ServiceContractorRepository contractorRepository,
                          SettingService settingService) {
        this.categoryRepository = categoryRepository;
        this.customerRepository = customerRepository;
        this.vehicleRepository = vehicleRepository;
        this.mechanicRepository = mechanicRepository;
        this.reviewRepository = reviewRepository;
        this.contractorRepository = contractorRepository;
        this.settingService = settingService;
    }

    @GetMapping({"/", "/home"})
    public String home(Model model) {
        Double avg = reviewRepository.findAverageRating();
        model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
        model.addAttribute("totalCustomers", customerRepository.count());
        model.addAttribute("totalVehicles", vehicleRepository.count());
        model.addAttribute("totalMechanics", mechanicRepository.count());
        model.addAttribute("totalReviews", reviewRepository.count());
        model.addAttribute("avgRating", avg != null && avg > 0 ? Math.round(avg * 10.0) / 10.0 : 4.8);
        model.addAttribute("topReviews", reviewRepository.findTop6ByOrderByCreatedAtDesc());
        model.addAttribute("topContractors", contractorRepository.findTop4ByOrderByRatingDesc());
        model.addAttribute("company", settingService.getCompanyInfo());
        return "showcase/home";
    }

    @RequestMapping("/access-denied")
    public String accessDenied() {
        return "error/403";
    }

    @GetMapping("/favicon.ico")
    public String favicon() {
        return "forward:/images/autocare-logo.jpg";
    }
}
