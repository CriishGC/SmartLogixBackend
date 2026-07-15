package com.smartlogix.shipment.maps;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChileanLocationParserTest {

    @Test
    void acceptsLatitudeAndLongitude() {
        GeoPoint point = ChileanLocationParser
                .parseCoordinates("-33.598475, -70.579128")
                .orElseThrow();

        assertThat(point.latitude()).isEqualTo(-33.598475);
        assertThat(point.longitude()).isEqualTo(-70.579128);
    }

    @Test
    void addsChileToAnAddressWhenCountryIsMissing() {
        String address = ChileanLocationParser.normalizeChileanAddress(
                "Avenida Concha y Toro 2730, Puente Alto, Santiago"
        );

        assertThat(address).endsWith(", Chile");
    }

    @Test
    void doesNotDuplicateChileInTheAddress() {
        String address = ChileanLocationParser.normalizeChileanAddress(
                "Moneda 1200, Santiago, Chile"
        );

        assertThat(address).isEqualTo("Moneda 1200, Santiago, Chile");
    }

    @Test
    void createsFallbacksWhenAddressContainsTwoStreets() {
        var candidates = ChileanLocationParser.geocodingCandidates(
                "Avenida Concha Y Toro, Av. San Carlos 1340, "
                        + "Puente Alto, Región Metropolitana"
        );

        assertThat(candidates).contains(
                "Avenida San Carlos 1340, Puente Alto, Región Metropolitana, Chile",
                "Avenida San Carlos, Puente Alto, Región Metropolitana, Chile"
        );
    }

    @Test
    void encodesChileanAddressOnlyOnceForNominatim() {
        String uri = OpenStreetMapRoutingProvider.buildGeocodingUri(
                "https://nominatim.openstreetmap.org",
                "Moneda 1200, Santiago, Región Metropolitana, Chile"
        ).toASCIIString();

        assertThat(uri)
                .contains("Moneda%201200")
                .contains("Regi%C3%B3n")
                .doesNotContain("%2520", "%25C3");
    }
}
