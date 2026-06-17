package com.smartlogix.shipment.service;

import com.smartlogix.shipment.domain.Shipment;
import com.smartlogix.shipment.domain.ShipmentStatus;
import com.smartlogix.shipment.dto.CreateShipmentRequest;
import com.smartlogix.shipment.dto.ShipmentResponse;
import com.smartlogix.shipment.exception.ShipmentNotFoundException;
import com.smartlogix.shipment.factory.ShipmentPlan;
import com.smartlogix.shipment.factory.ShipmentPlanFactory;
import com.smartlogix.shipment.factory.ShipmentPlanFactoryResolver;
import com.smartlogix.shipment.repository.ShipmentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ShipmentService {

    private final ShipmentRepository repository;
    private final ShipmentPlanFactoryResolver planFactoryResolver;

    public ShipmentService(
            ShipmentRepository repository,
            ShipmentPlanFactoryResolver planFactoryResolver
    ) {
        this.repository = repository;
        this.planFactoryResolver = planFactoryResolver;
    }

    public ShipmentResponse createShipment(CreateShipmentRequest request) {
        String destinationAddress = request.destinationAddress().trim();
        String normalizedAddress = destinationAddress.toLowerCase(Locale.ROOT);
        ShipmentPlanFactory planFactory = planFactoryResolver.resolve(normalizedAddress);
        ShipmentPlan shipmentPlan = planFactory.createPlan(normalizedAddress);

        Shipment shipment = new Shipment();
        shipment.setOrderNumber(request.orderNumber().trim().toUpperCase());
        shipment.setDestinationAddress(destinationAddress);
        shipment.setTotalUnits(request.totalUnits());
        shipment.setCarrier(shipmentPlan.carrier());
        shipment.setRouteCode(shipmentPlan.routeCode());
        shipment.setEstimatedDeliveryDate(LocalDate.now().plusDays(shipmentPlan.estimatedDeliveryDays()));
        shipment.setStatus(ShipmentStatus.PLANNED);
        shipment.setTrackingCode("SLX-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());

        return toResponse(repository.save(shipment));
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getShipments() {
        return repository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getByTrackingCode(String trackingCode) {
        Shipment shipment = repository.findByTrackingCode(trackingCode.trim().toUpperCase())
                .orElseThrow(() -> new ShipmentNotFoundException("No existe el envio " + trackingCode));
        return toResponse(shipment);
    }

    public ShipmentResponse updateStatus(String trackingCode, ShipmentStatus status) {
        Shipment shipment = repository.findByTrackingCode(trackingCode.trim().toUpperCase())
                .orElseThrow(() -> new ShipmentNotFoundException("No existe el envio " + trackingCode));
        shipment.setStatus(status);
        return toResponse(repository.save(shipment));
    }
    public ShipmentResponse updateShipment(String trackingCode, CreateShipmentRequest request) {
        try {
            System.out.println("=== UPDATE SHIPMENT ===");
            System.out.println("Tracking recibido: " + trackingCode);
            System.out.println("Request recibido: " + request);

            Shipment shipment = repository.findByTrackingCode(trackingCode.trim().toUpperCase())
                    .orElseThrow(() -> new ShipmentNotFoundException(
                            "No existe envío: " + trackingCode));

            if (request.orderNumber() == null || request.orderNumber().trim().isEmpty()) {
                throw new IllegalArgumentException("El número de pedido no puede estar vacío");
            }

            if (request.destinationAddress() == null || request.destinationAddress().trim().isEmpty()) {
                throw new IllegalArgumentException("La dirección de destino no puede estar vacía");
            }
            
            if (request.totalUnits() <= 0) {
                throw new IllegalArgumentException("Las unidades totales deben ser mayores a 0");
            }            

            shipment.setOrderNumber(request.orderNumber().trim().toUpperCase());
            shipment.setDestinationAddress(request.destinationAddress().trim());
            shipment.setTotalUnits(request.totalUnits());

            Shipment saved = repository.save(shipment);

            System.out.println("Shipment actualizado correctamente");

            return toResponse(saved);

        } catch (Exception e) {
            System.err.println("ERROR EN UPDATE SHIPMENT");
            e.printStackTrace();
            throw e;
        }
    }

public void deleteShipment(String trackingCode) {
    try {
        System.out.println("=== DELETE SHIPMENT ===");
        System.out.println("Tracking recibido: " + trackingCode);

        Shipment shipment = repository.findByTrackingCode(trackingCode.trim().toUpperCase())
                .orElseThrow(() -> new ShipmentNotFoundException(
                        "No existe envío: " + trackingCode));

        repository.delete(shipment);

        System.out.println("Shipment eliminado correctamente");

    } catch (Exception e) {
        System.err.println("ERROR EN DELETE SHIPMENT");
        e.printStackTrace();   // <-- imprime el error completo
        throw e;
    }
}
    
private ShipmentResponse toResponse(Shipment shipment) {
    return new ShipmentResponse(
            shipment.getTrackingCode(),
            shipment.getOrderNumber(),
            shipment.getDestinationAddress(),
            shipment.getTotalUnits(),
            shipment.getCarrier(),
            shipment.getRouteCode(),
            shipment.getEstimatedDeliveryDate(),
            shipment.getStatus(),
            shipment.getCreatedAt()
    );
    }
}
