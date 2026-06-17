package com.smartlogix.shipment.controller;

import com.smartlogix.shipment.domain.ShipmentStatus;
import com.smartlogix.shipment.dto.CreateShipmentRequest;
import com.smartlogix.shipment.dto.ShipmentResponse;
import com.smartlogix.shipment.service.ShipmentService;
import jakarta.validation.Valid;
import java.util.List;

import org.springframework.http.ResponseEntity;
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

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @PostMapping
    public ShipmentResponse createShipment(@Valid @RequestBody CreateShipmentRequest request) {
        return shipmentService.createShipment(request);
    }

    @GetMapping
    public List<ShipmentResponse> listShipments() {
        return shipmentService.getShipments();
    }

    @GetMapping("/{trackingCode}")
    public ShipmentResponse findByTrackingCode(@PathVariable String trackingCode) {
        return shipmentService.getByTrackingCode(trackingCode);
    }

    @PatchMapping("/{trackingCode}/status")
    public ShipmentResponse updateStatus(
            @PathVariable String trackingCode,
            @RequestParam ShipmentStatus value) {
        return shipmentService.updateStatus(trackingCode, value);
    }
    @PutMapping("/{trackingCode}")
    public ResponseEntity<?> updateShipment(
            @PathVariable String trackingCode,
            @Valid @RequestBody CreateShipmentRequest request) {
            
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
    public ResponseEntity<?> deleteShipment(@PathVariable String trackingCode) {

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
}
