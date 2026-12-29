package nodomain.freeyourgadget.gadgetbridge.util.maps;

import android.content.Context;

import androidx.annotation.Nullable;

import org.mapsforge.core.model.BoundingBox;
import org.mapsforge.core.model.LatLong;
import org.oscim.android.MapView;
import org.oscim.core.GeoPoint;
import org.oscim.core.MapPosition;
import org.oscim.layers.PathLayer;
import org.oscim.layers.tile.buildings.BuildingLayer;
import org.oscim.layers.tile.vector.VectorTileLayer;
import org.oscim.layers.tile.vector.labeling.LabelLayer;
import org.oscim.map.Map;
import org.oscim.theme.styles.LineStyle;
import org.oscim.tiling.source.mapfile.MultiMapFileTileSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Shows the offline maps in a VTM {@link MapView}, drawn with OpenGL. VTM reads the same .map
 * files and mapsforge render themes. The owner must forward onResume and onPause through
 * {@link MapsManager}, because the map view is a GLSurfaceView.
 */
final class VtmMapBackend implements MapBackend {
    private static final Logger LOG = LoggerFactory.getLogger(VtmMapBackend.class);

    private final MapView mapView;
    private final VtmMapDataLoader mapDataLoader;

    private VectorTileLayer tileLayer;
    private VtmIconSpacingHook iconSpacingHook;
    private MultiMapFileTileSource tileSource;
    private PathLayer pathLayer;

    private boolean isMapLoaded = false;

    VtmMapBackend(final Context context, final MapView mapView) {
        this.mapView = mapView;
        this.mapDataLoader = new VtmMapDataLoader(context);
    }

    private Map getMap() {
        return mapView.map();
    }

    @Override
    public void loadMaps() {
        final Map map = getMap();
        final VtmMapDataLoader.Result result = mapDataLoader.loadTileSource();
        isMapLoaded = result.getAnyLoaded();
        tileSource = result.getTileSource();

        if (tileLayer == null) {
            tileLayer = map.setBaseMap(tileSource);
            // Keep buildings and labels right above the base map, below any overlay
            map.layers().add(2, new BuildingLayer(map, tileLayer));
            iconSpacingHook = new VtmIconSpacingHook(mapDataLoader.resolveIconDistance());
            map.layers().add(3, new LabelLayer(map, tileLayer, iconSpacingHook));
        } else {
            iconSpacingHook.reset(mapDataLoader.resolveIconDistance());
            // setTileSource closes the previous source
            tileLayer.setTileSource(tileSource);
        }

        try {
            map.setTheme(mapDataLoader.resolveTheme());
        } catch (final Exception e) {
            LOG.error("Failed to load the map theme, using the default", e);
            map.setTheme(mapDataLoader.resolveDefaultTheme());
        }
        map.clearMap();
        map.updateMap(true);
    }

    @Override
    public boolean isMapLoaded() {
        return isMapLoaded;
    }

    @Override
    public void onDestroy() {
        if (tileSource != null) {
            tileSource.close();
            tileSource = null;
        }
        tileLayer = null;
        iconSpacingHook = null;
        pathLayer = null;
        isMapLoaded = false;
    }

    @Override
    public void setTrackPoints(final List<LatLong> points) {
        final List<GeoPoint> geoPoints = points.stream()
                .map(p -> new GeoPoint(p.latitude, p.longitude))
                .collect(Collectors.toList());

        if (pathLayer == null) {
            pathLayer = new PathLayer(getMap(), mapDataLoader.resolveTrackColor(), MapsManager.TRACK_WIDTH);
            getMap().layers().add(pathLayer);
        }
        pathLayer.setPoints(geoPoints);
    }

    /**
     * Waits for the layout when the view has no size yet, as VTM needs it to fit the box.
     */
    @Override
    public void setBoundingBox(final BoundingBox boundingBox) {
        if (mapView.getWidth() == 0 || mapView.getHeight() == 0) {
            mapView.post(() -> setBoundingBox(boundingBox));
            return;
        }
        final MapPosition position = new MapPosition();
        position.setByBoundingBox(
                new org.oscim.core.BoundingBox(
                        boundingBox.minLatitude,
                        boundingBox.minLongitude,
                        boundingBox.maxLatitude,
                        boundingBox.maxLongitude
                ),
                mapView.getWidth(),
                mapView.getHeight()
        );
        getMap().setMapPosition(position);
    }

    @Override
    public void setCenter(final LatLong center, final byte zoom) {
        final MapPosition position = new MapPosition();
        position.setPosition(center.latitude, center.longitude);
        position.setZoomLevel(zoom);
        getMap().setMapPosition(position);
    }

    @Nullable
    @Override
    public BoundingBox getMapBounds() {
        if (!isMapLoaded || tileSource == null) {
            return null;
        }
        final org.oscim.core.BoundingBox bounds = tileSource.getBoundingBox();
        if (bounds == null) {
            return null;
        }
        return new BoundingBox(
                bounds.getMinLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLatitude(),
                bounds.getMaxLongitude()
        );
    }

    @Override
    public void reload() {
        if (pathLayer != null) {
            pathLayer.setStyle(new LineStyle(mapDataLoader.resolveTrackColor(), MapsManager.TRACK_WIDTH));
        }

        loadMaps();
    }
}
