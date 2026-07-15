package com.smartlogix.order.controller;

import com.smartlogix.order.dto.BenefitResponse;
import com.smartlogix.order.dto.BenefitSelectionResponse;
import com.smartlogix.order.dto.PointsSummaryResponse;
import com.smartlogix.order.service.PointsService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @GetMapping("/selection")
    public ResponseEntity<BenefitSelectionResponse> getMySelectedBenefit(
            Authentication authentication
    ) {
        BenefitSelectionResponse selection = pointsService
                .getSelectedBenefit(authentication.getName());

        if (selection == null) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(selection);
    }

    @PostMapping("/selection/{benefitId}")
    public BenefitSelectionResponse selectBenefit(
            @PathVariable Long benefitId,
            Authentication authentication
    ) {
        return pointsService.selectBenefit(
                authentication.getName(),
                benefitId
        );
    }

    /*
     * Se mantiene temporalmente para que tu frontend actual
     * no falle mientras lo modificamos.
     *
     * Ya no descuenta puntos: solo selecciona el beneficio.
     */
    @PostMapping("/redeem/{benefitId}")
    public PointsSummaryResponse redeemBenefit(
            @PathVariable Long benefitId,
            Authentication authentication
    ) {
        return pointsService.redeemBenefit(
                authentication.getName(),
                benefitId
        );
    }

    @DeleteMapping("/selection")
    public ResponseEntity<Void> cancelSelectedBenefit(
            Authentication authentication
    ) {
        pointsService.cancelSelectedBenefit(authentication.getName());
        return ResponseEntity.noContent().build();
    }
}