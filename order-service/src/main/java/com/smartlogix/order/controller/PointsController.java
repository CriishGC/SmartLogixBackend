package com.smartlogix.order.controller;

import com.smartlogix.order.dto.BenefitResponse;
import com.smartlogix.order.dto.PointsSummaryResponse;
import com.smartlogix.order.service.PointsService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders/points")
public class PointsController {

    private final PointsService pointsService;

    public PointsController(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @GetMapping("/me")
    public PointsSummaryResponse getMyPoints(Authentication authentication) {
        return pointsService.getSummary(authentication.getName());
    }

    @GetMapping("/benefits")
    public List<BenefitResponse> getBenefits() {
        return pointsService.getBenefits();
    }

    @PostMapping("/redeem/{benefitId}")
    public PointsSummaryResponse redeemBenefit(
            @PathVariable Long benefitId,
            Authentication authentication
    ) {
        return pointsService.redeemBenefit(authentication.getName(), benefitId);
    }
}