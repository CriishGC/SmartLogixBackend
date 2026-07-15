package com.smartlogix.shipment.maps;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChileanLocationParser {

    private static final Pattern COORDINATES = Pattern.compile(
            "^\\s*([+-]?\\d{1,2}(?:[.,]\\d+)?)\\s*[,;]\\s*"
                    + "([+-]?\\d{1,3}(?:[.,]\\d+)?)\\s*$"
    );

    private ChileanLocationParser() {
    }

    public static Optional<GeoPoint> parseCoordinates(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }

        Matcher matcher = COORDINATES.matcher(input);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        double latitude = Double.parseDouble(
                matcher.group(1).replace(',', '.')
        );
        double longitude = Double.parseDouble(
                matcher.group(2).replace(',', '.')
        );

        if (latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180) {
            throw new MapRoutingException(
                    "Las coordenadas deben usar el formato latitud, longitud."
            );
        }

        return Optional.of(new GeoPoint(latitude, longitude));
    }

    public static String normalizeChileanAddress(String address) {
        if (address == null || address.isBlank()) {
            throw new MapRoutingException("La direccion de destino es obligatoria.");
        }

        String cleanAddress = address.trim();
        if (cleanAddress.toLowerCase(Locale.ROOT).contains("chile")) {
            return cleanAddress;
        }

        return cleanAddress + ", Chile";
    }

    public static List<String> geocodingCandidates(String address) {
        String normalized = normalizeChileanAddress(address);
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(normalized);

        String expanded = expandStreetAbbreviations(normalized);
        candidates.add(expanded);

        String[] parts = expanded.split("\\s*,\\s*");
        int numberedStreetIndex = findNumberedStreet(parts);
        if (numberedStreetIndex > 0) {
            String preferredStreet = joinFrom(parts, numberedStreetIndex);
            candidates.add(preferredStreet);
            candidates.add(removeStreetNumber(preferredStreet));
        } else {
            candidates.add(removeStreetNumber(expanded));
        }

        candidates.removeIf(String::isBlank);
        return new ArrayList<>(candidates);
    }

    private static String expandStreetAbbreviations(String address) {
        return address
                .replaceAll("(?i)\\bAv\\.?\\s+", "Avenida ")
                .replaceAll("(?i)\\bPje\\.?\\s+", "Pasaje ")
                .replaceAll("(?i)\\bSta\\.?\\s+", "Santa ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static int findNumberedStreet(String[] parts) {
        for (int index = 0; index < parts.length; index++) {
            if (parts[index].matches(".*\\d+.*")) {
                return index;
            }
        }
        return -1;
    }

    private static String joinFrom(String[] parts, int startIndex) {
        StringBuilder result = new StringBuilder();
        for (int index = startIndex; index < parts.length; index++) {
            if (!parts[index].isBlank()) {
                if (result.length() > 0) {
                    result.append(", ");
                }
                result.append(parts[index].trim());
            }
        }
        return result.toString();
    }

    private static String removeStreetNumber(String address) {
        int firstComma = address.indexOf(',');
        String street = firstComma >= 0 ? address.substring(0, firstComma) : address;
        String locality = firstComma >= 0 ? address.substring(firstComma) : "";
        String streetWithoutNumber = street
                .replaceAll("\\s+\\d+[A-Za-z]?\\s*$", "")
                .trim();
        return streetWithoutNumber + locality;
    }
}
