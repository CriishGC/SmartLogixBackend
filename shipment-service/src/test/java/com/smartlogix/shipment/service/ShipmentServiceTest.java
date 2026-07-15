package com.smartlogix.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.smartlogix.shipment.domain.Shipment;
import com.smartlogix.shipment.dto.CreateShipmentRequest;
import com.smartlogix.shipment.dto.ShipmentResponse;
import com.smartlogix.shipment.factory.ShipmentPlan;
import com.smartlogix.shipment.factory.ShipmentPlanFactory;
import com.smartlogix.shipment.factory.ShipmentPlanFactoryResolver;
import com.smartlogix.shipment.maps.GeoPoint;
import com.smartlogix.shipment.maps.MapRoute;
import com.smartlogix.shipment.maps.MapRoutingProvider;
import com.smartlogix.shipment.repository.ShipmentRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock
    private ShipmentRepository repository;

    @Mock
    private ShipmentPlanFactoryResolver planFactoryResolver;

    @Mock
    private ShipmentPlanFactory planFactory;

    @Mock
    private MapRoutingProvider mapRoutingProvider;

    private ShipmentService shipmentService;

    @BeforeEach
    void setUp() {
        shipmentService = new ShipmentService(
                repository,
                planFactoryResolver,
                mapRoutingProvider
        );

        org.mockito.Mockito.lenient().when(planFactoryResolver.resolve(anyString())).thenReturn(planFactory);
        org.mockito.Mockito.lenient().when(planFactory.createPlan(anyString())).thenReturn(
                new ShipmentPlan("Chilexpress", "RUTA-CEN-101", 2)
        );
        org.mockito.Mockito.lenient().when(repository.save(any(Shipment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createShipmentStoresOpenStreetMapRoute() {
        when(mapRoutingProvider.calculateRoute(anyString())).thenReturn(
                new MapRoute(
                        new GeoPoint(-33.4489, -70.6693),
                        new GeoPoint(-33.4254, -70.6154),
                        8.7,
                        24,
                        "{\"type\":\"LineString\",\"coordinates\":[]}"
                )
        );

        ShipmentResponse response = shipmentService.createShipment(
                new CreateShipmentRequest(
                        "ORD-001",
                        "cliente1",
                        "Av. Providencia 1234, Santiago",
                        3
                )
        );

        ArgumentCaptor<Shipment> captor = ArgumentCaptor.forClass(Shipment.class);
        org.mockito.Mockito.verify(repository).save(captor.capture());
        Shipment saved = captor.getValue();

        assertThat(response.mapStatus()).isEqualTo("AVAILABLE");
        assertThat(response.customerUsername()).isEqualTo("cliente1");
        assertThat(response.distanceKm()).isEqualTo(8.7);
        assertThat(response.estimatedDurationMinutes()).isEqualTo(24);
        assertThat(saved.getDestinationLatitude()).isEqualTo(-33.4254);
        assertThat(saved.getRouteGeometry()).contains("LineString");
    }

    @Test
    void createShipmentUsesFallbackWhenMapProviderFails() {
        when(mapRoutingProvider.calculateRoute(anyString()))
                .thenThrow(new IllegalStateException("Proveedor temporalmente no disponible"));

        ShipmentResponse response = shipmentService.createShipment(
                new CreateShipmentRequest(
                        "ORD-002",
                        "cliente2",
                        "Direccion de demostracion, Santiago",
                        1
                )
        );

        assertThat(response.mapStatus()).isEqualTo("UNAVAILABLE");
        assertThat(response.distanceKm()).isNull();
        assertThat(response.trackingCode()).startsWith("SLX-");
    }

    @Test
    void normalUserCannotReadAnotherCustomersShipment() {
        when(repository.findByTrackingCodeAndCustomerUsernameIgnoreCase(
                "SLX-PRIVADO",
                "cliente1"
        )).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                shipmentService.getByTrackingCodeForAuthenticatedUser(
                        "SLX-PRIVADO",
                        "cliente1",
                        false
                )
        ).hasMessageContaining("asociado a tu usuario");

        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
                .findByTrackingCode("SLX-PRIVADO");
    }
}
