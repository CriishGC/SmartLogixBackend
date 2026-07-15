package com.smartlogix.shipment.controller;

import com.smartlogix.shipment.domain.ShipmentStatus;
import com.smartlogix.shipment.dto.CreateShipmentRequest;
import com.smartlogix.shipment.dto.ShipmentResponse;
import com.smartlogix.shipment.dto.ShipmentRouteResponse;
import com.smartlogix.shipment.service.ShipmentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private static final Set<String> PRIVILEGED_ROLES = Set.of(
            "ROLE_ADMIN",
            "ADMIN",
            "ROLE_WAREHOUSE_MANAGER",
            "WAREHOUSE_MANAGER"
    );

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @PostMapping
    public ShipmentResponse createShipment(
            @Valid @RequestBody CreateShipmentRequest request,
            Authentication authentication
    ) {
        requireShipmentManager(authentication);
        return shipmentService.createShipment(
                request,
                getAuthenticatedUsername(authentication),
                true
        );
    }

    @GetMapping
    public List<ShipmentResponse> listShipments(Authentication authentication) {
        return shipmentService.getShipmentsForAuthenticatedUser(
                getAuthenticatedUsername(authentication),
                canManageAllShipments(authentication)
        );
    }

    @GetMapping("/{trackingCode}")
    public ShipmentResponse findByTrackingCode(
            @PathVariable String trackingCode,
            Authentication authentication
    ) {
        return shipmentService.getByTrackingCodeForAuthenticatedUser(
                trackingCode,
                getAuthenticatedUsername(authentication),
                canManageAllShipments(authentication)
        );
    }

    @GetMapping("/{trackingCode}/route")
    public ShipmentRouteResponse findRoute(
            @PathVariable String trackingCode,
            Authentication authentication
    ) {
        return shipmentService.getRouteForAuthenticatedUser(
                trackingCode,
                getAuthenticatedUsername(authentication),
                canManageAllShipments(authentication)
        );
    }

    @PatchMapping("/{trackingCode}/status")
    public ShipmentResponse updateStatus(
            @PathVariable String trackingCode,
            @RequestParam ShipmentStatus value,
            Authentication authentication) {
        requireShipmentManager(authentication);
        return shipmentService.updateStatus(trackingCode, value);
    }
    @PutMapping("/{trackingCode}")
    public ResponseEntity<?> updateShipment(
            @PathVariable String trackingCode,
            @Valid @RequestBody CreateShipmentRequest request,
            Authentication authentication) {
        requireShipmentManager(authentication);
            
        try {
            System.out.println("=== CONTROLLER UPDATE ===");
            System.out.println("Tracking: " + trackingCode);
            System.out.println("Request: " + request);
        
            ShipmentResponse response = shipmentService.updateShipment(trackingCode, request);
        
            return ResponseEntity.ok(response);
        
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body("Datos inválidos: " + e.getMessage());
        
        } catch (Exception e) {
            System.err.println("ERROR EN CONTROLLER UPDATE");
            e.printStackTrace();
        
            return ResponseEntity.internalServerError()
                    .body("Error al actualizar shipment: "
                            + e.getClass().getSimpleName()
                            + " - "
                            + e.getMessage());
        }
    }

    @DeleteMapping("/{trackingCode}")
    public ResponseEntity<?> deleteShipment(
            @PathVariable String trackingCode,
            Authentication authentication) {

        requireShipmentManager(authentication);

        try {
            System.out.println("=== CONTROLLER DELETE ===");
            System.out.println("Tracking: " + trackingCode);

            shipmentService.deleteShipment(trackingCode);

            return ResponseEntity.noContent().build();

        } catch (Exception e) {
            System.err.println("ERROR EN CONTROLLER DELETE");
            e.printStackTrace();

            return ResponseEntity.internalServerError()
                    .body("Error al eliminar shipment: " + e.getClass().getSimpleName()
                            + " - " + e.getMessage());
        }
    }

    private boolean canManageAllShipments(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        return authentication.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PRIVILEGED_ROLES::contains);
    }

    private void requireShipmentManager(Authentication authentication) {
        if (!canManageAllShipments(authentication)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permisos para administrar envios."
            );
        }
    }

    private String getAuthenticatedUsername(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesion para acceder a envios."
            );
        }
        return authentication.getName().trim().toLowerCase();
    }
}
