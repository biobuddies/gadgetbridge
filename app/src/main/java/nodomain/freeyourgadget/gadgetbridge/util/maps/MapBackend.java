package nodomain.freeyourgadget.gadgetbridge.util.maps;

import androidx.annotation.Nullable;

import org.mapsforge.core.model.BoundingBox;
import org.mapsforge.core.model.LatLong;

import java.util.List;

/**
 * The map library behind {@link MapsManager}: mapsforge (default) or VTM (OpenGL), see
 * {@link MapsManager#PREF_USE_VTM}. The positions use the mapsforge types in both cases.
 */
interface MapBackend {
    void loadMaps();

    boolean isMapLoaded();

    void onDestroy();

    /** Shows the track as a line, or updates it. */
    void setTrackPoints(List<LatLong> points);

    void setBoundingBox(BoundingBox boundingBox);

    void setCenter(LatLong center, byte zoom);

    @Nullable
    BoundingBox getMapBounds();

    /** Applies the changed settings: maps folder, theme and track color. */
    void reload();
}
