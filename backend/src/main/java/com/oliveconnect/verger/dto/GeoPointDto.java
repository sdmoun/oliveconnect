package com.oliveconnect.verger.dto;

import jakarta.validation.constraints.NotNull;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

public record GeoPointDto(
        @NotNull Double longitude,
        @NotNull Double latitude
) {
    public GeoJsonPoint toGeoJsonPoint() {
        return new GeoJsonPoint(longitude, latitude);
    }

    public static GeoPointDto from(GeoJsonPoint point) {
        if (point == null) {
            return null;
        }
        return new GeoPointDto(point.getX(), point.getY());
    }
}
