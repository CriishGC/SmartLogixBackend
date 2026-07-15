package com.smartlogix.shipment.maps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class OpenStreetMapRoutingProvider implements MapRoutingProvider {

    private static final long NOMINATIM_MIN_INTERVAL_MS = 1_050L;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String nominatimBaseUrl;
    private final String osrmBaseUrl;
    private final String userAgent;
    private final GeoPoint warehouseLocation;
    private final Map<String, GeoPoint> geocodingCache = new ConcurrentHashMap<>();

    private long lastNominatimRequestAt;

    public OpenStreetMapRoutingProvider(
            RestTemplateBuilder restTemplateBuilder,
            ObjectMapper objectMapper,
            @Value("${maps.openstreetmap.nominatim-base-url}") String nominatimBaseUrl,
            @Value("${maps.openstreetmap.osrm-base-url}") String osrmBaseUrl,
            @Value("${maps.openstreetmap.user-agent}") String userAgent,
            @Value("${maps.warehouse.latitude}") double warehouseLatitude,
            @Value("${maps.warehouse.longitude}") double warehouseLongitude
    ) {
        this.restTemplate = restTemplateBuilder
                .setConnectTimeout(Duration.ofSeconds(5))
                .setReadTimeout(Duration.ofSeconds(8))
                .build();
        this.objectMapper = objectMapper;
        this.nominatimBaseUrl = removeTrailingSlash(nominatimBaseUrl);
        this.osrmBaseUrl = removeTrailingSlash(osrmBaseUrl);
        this.userAgent = userAgent;
        this.warehouseLocation = new GeoPoint(warehouseLatitude, warehouseLongitude);
    }

    @Override
    public MapRoute calculateRoute(String destinationAddress) {
        if (destinationAddress == null || destinationAddress.isBlank()) {
            throw new MapRoutingException("La direccion de destino es obligatoria.");
        }

        GeoPoint destination = ChileanLocationParser
                .parseCoordinates(destinationAddress)
                .orElseGet(() -> geocode(destinationAddress));
        JsonNode route = requestRoute(warehouseLocation, destination);

        JsonNode routes = route.path("routes");
        if (!"Ok".equals(route.path("code").asText()) || !routes.isArray() || routes.isEmpty()) {
            throw new MapRoutingException("OpenStreetMap no encontro una ruta para la direccion indicada.");
        }

        JsonNode firstRoute = routes.get(0);
        double distanceKm = firstRoute.path("distance").asDouble() / 1_000.0;
        long durationMinutes = Math.max(1L, Math.round(firstRoute.path("duration").asDouble() / 60.0));

        try {
            String geometry = objectMapper.writeValueAsString(firstRoute.path("geometry"));
            return new MapRoute(
                    warehouseLocation,
                    destination,
                    round(distanceKm, 2),
                    durationMinutes,
                    geometry
            );
        } catch (Exception ex) {
            throw new MapRoutingException("No fue posible interpretar la ruta calculada.", ex);
        }
    }

    private GeoPoint geocode(String address) {
        List<String> candidates = ChileanLocationParser.geocodingCandidates(address);

        for (String candidate : candidates) {
            String cacheKey = candidate.toLowerCase(Locale.ROOT);
            GeoPoint cached = geocodingCache.get(cacheKey);
            if (cached != null) {
                return cached;
            }

            Optional<GeoPoint> result = geocodeCandidate(candidate);
            if (result.isPresent()) {
                GeoPoint point = result.get();
                geocodingCache.put(cacheKey, point);
                return point;
            }
        }

        throw new MapRoutingException(
                "No se encontro la direccion en OpenStreetMap: "
                        + address
                        + ". Usa una sola calle con numero, comuna y region; "
                        + "o coordenadas en formato latitud, longitud."
        );
    }

    private Optional<GeoPoint> geocodeCandidate(String address) {
        throttleNominatim();

        URI url = buildGeocodingUri(nominatimBaseUrl, address);

        try {
            JsonNode response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    new HttpEntity<>(requestHeaders()),
                    JsonNode.class
            ).getBody();

            if (response == null || !response.isArray() || response.isEmpty()) {
                return Optional.empty();
            }

            JsonNode result = response.get(0);
            GeoPoint point = new GeoPoint(
                    Double.parseDouble(result.path("lat").asText()),
                    Double.parseDouble(result.path("lon").asText())
            );
            return Optional.of(point);
        } catch (MapRoutingException ex) {
            throw ex;
        } catch (RestClientException | NumberFormatException ex) {
            throw new MapRoutingException("No fue posible consultar la geocodificacion de OpenStreetMap.", ex);
        }
    }

    static URI buildGeocodingUri(String baseUrl, String address) {
        return UriComponentsBuilder
                .fromHttpUrl(removeTrailingSlashStatic(baseUrl) + "/search")
                .queryParam("format", "jsonv2")
                .queryParam("limit", 1)
                .queryParam("countrycodes", "cl")
                .queryParam("addressdetails", 1)
                .queryParam("q", address)
                .build()
                .encode()
                .toUri();
    }

    private JsonNode requestRoute(GeoPoint origin, GeoPoint destination) {
        String coordinates = origin.longitude() + "," + origin.latitude()
                + ";" + destination.longitude() + "," + destination.latitude();

        URI url = UriComponentsBuilder
                .fromHttpUrl(osrmBaseUrl + "/route/v1/driving/" + coordinates)
                .queryParam("overview", "full")
                .queryParam("geometries", "geojson")
                .build()
                .encode()
                .toUri();

        try {
            JsonNode response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    new HttpEntity<>(requestHeaders()),
                    JsonNode.class
            ).getBody();

            if (response == null) {
                throw new MapRoutingException("El servicio de rutas de OpenStreetMap no respondio.");
            }
            return response;
        } catch (MapRoutingException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new MapRoutingException("No fue posible calcular la ruta con OSRM.", ex);
        }
    }

    private HttpHeaders requestHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.USER_AGENT, userAgent);
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, "es-CL,es;q=0.9");
        return headers;
    }

    private synchronized void throttleNominatim() {
        long waitMs = NOMINATIM_MIN_INTERVAL_MS
                - (System.currentTimeMillis() - lastNominatimRequestAt);
        if (waitMs > 0) {
            try {
                Thread.sleep(waitMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new MapRoutingException("La consulta de mapas fue interrumpida.", ex);
            }
        }
        lastNominatimRequestAt = System.currentTimeMillis();
    }

    private String removeTrailingSlash(String value) {
        return removeTrailingSlashStatic(value);
    }

    private static String removeTrailingSlashStatic(String value) {
        return value != null && value.endsWith("/")
                ? value.substring(0, value.length() - 1)
                : value;
    }

    private double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
