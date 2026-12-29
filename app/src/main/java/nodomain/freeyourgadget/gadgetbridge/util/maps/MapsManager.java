/*  Copyright (C) 2024-2026 José Rebelo, Daniele Gobbetti

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package nodomain.freeyourgadget.gadgetbridge.util.maps;

import android.content.Context;

import androidx.annotation.Nullable;

import org.mapsforge.core.model.BoundingBox;
import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.util.LatLongUtils;

import java.util.List;
import java.util.stream.Collectors;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;
import nodomain.freeyourgadget.gadgetbridge.model.GPSCoordinate;
import nodomain.freeyourgadget.gadgetbridge.util.Accumulator;

/**
 * Shows the offline maps, and optionally a track, in a {@link GBMapView}. The map is drawn by
 * mapsforge, or by VTM (OpenGL) when {@link #PREF_USE_VTM} is enabled.
 * <p>
 * The owner must forward {@link #onResume()}, {@link #onPause()} and {@link #onDestroy()}: the
 * VTM map view is a GLSurfaceView.
 */
public final class MapsManager {
    public static final String PREF_MAPS_FOLDER = "maps_folder";
    public static final String PREF_TRACK_COLOR = "maps_track_color";
    public static final String PREF_MAP_THEME = "maps_theme";
    public static final String PREF_MAP_THEME_DARK = "maps_theme_dark";
    /** Theme value that uses the user-picked theme file instead of a bundled theme. */
    public static final String MAP_THEME_VALUE_CUSTOM = "custom";
    /** Content URI of the user-picked render theme, used when the theme is custom. */
    public static final String PREF_MAP_THEME_CUSTOM_URI = "maps_theme_custom_uri";
    /** Content URI of the user-picked render theme, used in dark mode when the dark theme is custom. */
    public static final String PREF_MAP_THEME_DARK_CUSTOM_URI = "maps_theme_dark_custom_uri";
    /** Draw the maps with VTM (OpenGL) instead of mapsforge. Disabled by default. */
    public static final String PREF_USE_VTM = "maps_use_vtm";
    /** Minimum distance on screen between the icons of the VTM maps, in dp. 0 shows all the icons. */
    public static final String PREF_VTM_ICON_DISTANCE = "maps_vtm_icon_distance";
    public static final int VTM_ICON_DISTANCE_DEFAULT = 64;
    public static final int VTM_ICON_DISTANCE_MAX = 500;

    static final float TRACK_WIDTH = 8f;

    private final GBMapView mapView;
    private final MapBackend backend;

    public MapsManager(final Context context, final GBMapView mapView) {
        this.mapView = mapView;
        if (mapView.isVtm()) {
            this.backend = new VtmMapBackend(context, mapView.getVtmView());
        } else {
            this.backend = new MapsforgeMapBackend(context, mapView.getMapsforgeView());
        }
    }

    /**
     * Whether the maps are drawn by VTM. Read when a {@link GBMapView} is created, so a change
     * applies to the maps opened afterwards.
     */
    public static boolean isVtmEnabled() {
        return GBApplication.getPrefs().getBoolean(PREF_USE_VTM, false);
    }

    public void loadMaps() {
        backend.loadMaps();
    }

    public boolean isMapLoaded() {
        return backend.isMapLoaded();
    }

    public void onResume() {
        mapView.onResume();
    }

    public void onPause() {
        mapView.onPause();
    }

    public void onDestroy() {
        backend.onDestroy();
        mapView.onDestroy();
    }

    private BoundingBox minimalBoundingBox(double minLat, double minLon, double maxLat, double maxLon) {
        final LatLong center = new LatLong(minLat + (maxLat - minLat) / 2, minLon + (maxLon - minLon) / 2);
        final double minLatDistance = LatLongUtils.latitudeDistance(1000);
        final double minLonDistance = LatLongUtils.longitudeDistance(1000, center.latitude);
        if ((maxLat - minLat) < minLatDistance) {
            maxLat = center.latitude + minLatDistance/2;
            minLat = center.latitude - minLatDistance/2;
        }
        if ((maxLon - minLon) < minLonDistance) {
            maxLon = center.longitude + minLonDistance/2;
            minLon = center.longitude - minLonDistance/2;
        }

        return new BoundingBox(minLat, minLon, maxLat, maxLon);
    }

    public void setTrack(final List<? extends GPSCoordinate> trackPoints) {
        final Accumulator latitudeAccumulator = new Accumulator();
        final Accumulator longitudeAccumulator = new Accumulator();
        for (GPSCoordinate trackPoint : trackPoints) {
            latitudeAccumulator.add(trackPoint.getLatitude());
            longitudeAccumulator.add(trackPoint.getLongitude());
        }
        final double maxLat = latitudeAccumulator.getMax();
        final double minLat = latitudeAccumulator.getMin();
        final double maxLon = longitudeAccumulator.getMax();
        final double minLon = longitudeAccumulator.getMin();

        final List<LatLong> points = trackPoints.stream()
                .map(p -> new LatLong(p.getLatitude(), p.getLongitude()))
                .collect(Collectors.toList());

        backend.setTrackPoints(points);

        setBoundingBox(minimalBoundingBox(minLat, minLon, maxLat, maxLon));
    }

    /**
     * Moves the view to fit the bounding box.
     */
    public void setBoundingBox(final BoundingBox boundingBox) {
        backend.setBoundingBox(boundingBox);
    }

    /**
     * Moves the view to the center at the zoom level.
     */
    public void setCenter(final LatLong center, final byte zoom) {
        backend.setCenter(center, zoom);
    }

    /**
     * Returns the area that the loaded map files cover, or null if no map file is loaded.
     */
    @Nullable
    public BoundingBox getMapBounds() {
        return backend.getMapBounds();
    }

    public void reload() {
        backend.reload();
    }
}
