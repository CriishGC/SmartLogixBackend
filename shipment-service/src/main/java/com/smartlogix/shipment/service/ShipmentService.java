package com.smartlogix.shipment.service;

import com.smartlogix.shipment.domain.Shipment;
import com.smartlogix.shipment.domain.ShipmentStatus;
import com.smartlogix.shipment.dto.CreateShipmentRequest;
import com.smartlogix.shipment.dto.ShipmentResponse;
import com.smartlogix.shipment.dto.ShipmentRouteResponse;
import com.smartlogix.shipment.exception.ShipmentNotFoundException;
import com.smartlogix.shipment.factory.ShipmentPlan;
import com.smartlogix.shipment.factory.ShipmentPlanFactory;
import com.smartlogix.shipment.factory.ShipmentPlanFactoryResolver;
import com.smartlogix.shipment.maps.MapRoute;
import com.smartlogix.shipment.maps.MapRoutingProvider;
import com.smartlogix.shipment.repository.ShipmentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ShipmentService {

    private static final Logger log = LoggerFactory.getLogger(ShipmentService.class);

    private final ShipmentRepository repository;
    private final ShipmentPlanFactoryResolver planFactoryResolver;
    private final MapRoutingProvider mapRoutingProvider;

    public ShipmentService(
            ShipmentRepository repository,
            ShipmentPlanFactoryResolver planFactoryResolver,
            MapRoutingProvider mapRoutingProvider
    ) {
        this.repository = repository;
        this.planFactoryResolver = planFactoryResolver;
        this.mapRoutingProvider = mapRoutingProvider;
    }

    public ShipmentResponse createShipment(CreateShipmentRequest request) {
        return createShipment(request, request.customerUsername(), true);
    }

    public ShipmentResponse createShipment(
            CreateShipmentRequest request,
            String authenticatedUsername,
            boolean canManageAll
    ) {
        String destinationAddress = request.destinationAddress().trim();
        ShipmentPlan shipmentPlan = resolveShipmentPlan(destinationAddress);
        String ownerUsername = canManageAll
                ? normalizeUsername(request.customerUsername())
                : normalizeUsername(authenticatedUsername);

        Shipment shipment = new Shipment();
        shipment.setOrderNumber(request.orderNumber().trim().toUpperCase());
        shipment.setCustomerUsername(ownerUsername);
        shipment.setDestinationAddress(destinationAddress);
        shipment.setTotalUnits(request.totalUnits());
        shipment.setCarrier(shipmentPlan.carrier());
        shipment.setRouteCode(shipmentPlan.routeCode());
        shipment.setEstimatedDeliveryDate(
                LocalDate.now().plusDays(shipmentPlan.estimatedDeliveryDays())
        );
        shipment.setStatus(ShipmentStatus.PLANNED);
        shipment.setTrackingCode(
                "SLX-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase()
        );

        applyMapRoute(shipment);
        return toResponse(repository.save(shipment));
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getShipments() {
        return repository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getShipmentsForAuthenticatedUser(
            String authenticatedUsername,
            boolean canManageAll
    ) {
        if (canManageAll) {
            return getShipments();
        }

        return repository
                .findByCustomerUsernameIgnoreCaseOrderByCreatedAtDesc(
                        normalizeUsername(authenticatedUsername)
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getByTrackingCode(String trackingCode) {
        return toResponse(loadByTrackingCode(trackingCode));
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getByTrackingCodeForAuthenticatedUser(
            String trackingCode,
            String authenticatedUsername,
            boolean canManageAll
    ) {
        return toResponse(loadAccessibleShipment(
                trackingCode,
                authenticatedUsername,
                canManageAll
        ));
    }

    @Transactional(readOnly = true)
    public ShipmentRouteResponse getRoute(String trackingCode) {
        Shipment shipment = loadByTrackingCode(trackingCode);

        return toRouteResponse(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentRouteResponse getRouteForAuthenticatedUser(
            String trackingCode,
            String authenticatedUsername,
            boolean canManageAll
    ) {
        Shipment shipment = loadAccessibleShipment(
                trackingCode,
                authenticatedUsername,
                canManageAll
        );

        return toRouteResponse(shipment);
    }

    private ShipmentRouteResponse toRouteResponse(Shipment shipment) {

        return new ShipmentRouteResponse(
                shipment.getTrackingCode(),
                shipment.getDestinationAddress(),
                shipment.getOriginLatitude(),
                shipment.getOriginLongitude(),
                shipment.getDestinationLatitude(),
                shipment.getDestinationLongitude(),
                shipment.getDistanceKm(),
                shipment.getEstimatedDurationMinutes(),
                shipment.getRouteGeometry(),
                shipment.getMapStatus(),
                shipment.getMapError(),
                "OpenStreetMap / OSRM"
        );
    }

    public ShipmentResponse updateStatus(String trackingCode, ShipmentStatus status) {
        Shipment shipment = loadByTrackingCode(trackingCode);
        shipment.setStatus(status);
        return toResponse(repository.save(shipment));
    }

    public ShipmentResponse updateShipment(
            String trackingCode,
            CreateShipmentRequest request
    ) {
        Shipment shipment = loadByTrackingCode(trackingCode);

        if (request.orderNumber() == null || request.orderNumber().isBlank()) {
            throw new IllegalArgumentException("El numero de pedido no puede estar vacio");
        }
        if (request.destinationAddress() == null || request.destinationAddress().isBlank()) {
            throw new IllegalArgumentException("La direccion de destino no puede estar vacia");
        }
        if (request.totalUnits() <= 0) {
            throw new IllegalArgumentException("Las unidades totales deben ser mayores a 0");
        }

        String destinationAddress = request.destinationAddress().trim();
        ShipmentPlan shipmentPlan = resolveShipmentPlan(destinationAddress);

        shipment.setOrderNumber(request.orderNumber().trim().toUpperCase());
        shipment.setDestinationAddress(destinationAddress);
        shipment.setTotalUnits(request.totalUnits());
        shipment.setCarrier(shipmentPlan.carrier());
        shipment.setRouteCode(shipmentPlan.routeCode());
        shipment.setEstimatedDeliveryDate(
                LocalDate.now().plusDays(shipmentPlan.estimatedDeliveryDays())
        );

        applyMapRoute(shipment);
        return toResponse(repository.save(shipment));
    }

    public void deleteShipment(String trackingCode) {
        repository.delete(loadByTrackingCode(trackingCode));
    }

    private ShipmentPlan resolveShipmentPlan(String destinationAddress) {
        String normalizedAddress = destinationAddress.toLowerCase(Locale.ROOT);
        ShipmentPlanFactory planFactory = planFactoryResolver.resolve(normalizedAddress);
        return planFactory.createPlan(normalizedAddress);
    }

    private Shipment loadByTrackingCode(String trackingCode) {
        if (trackingCode == null || trackingCode.isBlank()) {
            throw new IllegalArgumentException("El codigo de tracking es obligatorio");
        }

        return repository.findByTrackingCode(trackingCode.trim().toUpperCase())
                .orElseThrow(() -> new ShipmentNotFoundException(
                        "No existe envio: " + trackingCode
                ));
    }

    private Shipment loadAccessibleShipment(
            String trackingCode,
            String authenticatedUsername,
            boolean canManageAll
    ) {
        if (canManageAll) {
            return loadByTrackingCode(trackingCode);
        }
        if (trackingCode == null || trackingCode.isBlank()) {
            throw new IllegalArgumentException("El codigo de tracking es obligatorio");
        }

        return repository
                .findByTrackingCodeAndCustomerUsernameIgnoreCase(
                        trackingCode.trim().toUpperCase(),
                        normalizeUsername(authenticatedUsername)
                )
                .orElseThrow(() -> new ShipmentNotFoundException(
                        "No existe envio asociado a tu usuario: " + trackingCode
                ));
    }

    private String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("El usuario propietario es obligatorio");
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private void applyMapRoute(Shipment shipment) {
        try {
            MapRoute route = mapRoutingProvider.calculateRoute(
                    shipment.getDestinationAddress()
            );
            shipment.setOriginLatitude(route.origin().latitude());
            shipment.setOriginLongitude(route.origin().longitude());
            shipment.setDestinationLatitude(route.destination().latitude());
            shipment.setDestinationLongitude(route.destination().longitude());
            shipment.setDistanceKm(route.distanceKm());
            shipment.setEstimatedDurationMinutes(route.estimatedDurationMinutes());
            shipment.setRouteGeometry(route.geometryGeoJson());
            shipment.setMapStatus("AVAILABLE");
            shipment.setMapError(null);
        } catch (RuntimeException ex) {
            log.warn(
                    "No fue posible calcular el mapa para {}: {}",
                    shipment.getDestinationAddress(),
                    ex.getMessage()
            );
            clearMapRoute(shipment);
            shipment.setMapStatus("UNAVAILABLE");
            shipment.setMapError(limitMessage(ex.getMessage()));
        }
    }

    private void clearMapRoute(Shipment shipment) {
        shipment.setOriginLatitude(null);
        shipment.setOriginLongitude(null);
        shipment.setDestinationLatitude(null);
        shipment.setDestinationLongitude(null);
        shipment.setDistanceKm(null);
        shipment.setEstimatedDurationMinutes(null);
        shipment.setRouteGeometry(null);
    }

    private String limitMessage(String message) {
        if (message == null || message.isBlank()) {
            return "El proveedor de mapas no esta disponible.";
        }
        return message.length() > 250 ? message.substring(0, 250) : message;
    }

    private ShipmentResponse toResponse(Shipment shipment) {
        return new ShipmentResponse(
                shipment.getTrackingCode(),
                shipment.getOrderNumber(),
                shipment.getCustomerUsername(),
                shipment.getDestinationAddress(),
                shipment.getTotalUnits(),
                shipment.getCarrier(),
                shipment.getRouteCode(),
                shipment.getEstimatedDeliveryDate(),
                shipment.getStatus(),
                shipment.getCreatedAt(),
                shipment.getDistanceKm(),
                shipment.getEstimatedDurationMinutes(),
                shipment.getMapStatus()
        );
    }
}
