package nodomain.freeyourgadget.gadgetbridge.util.maps;

import android.content.Context;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

import org.mapsforge.core.graphics.Paint;
import org.mapsforge.core.graphics.Style;
import org.mapsforge.core.model.BoundingBox;
import org.mapsforge.core.model.Dimension;
import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.util.LatLongUtils;
import org.mapsforge.map.android.graphics.AndroidGraphicFactory;
import org.mapsforge.map.android.util.AndroidUtil;
import org.mapsforge.map.android.view.MapView;
import org.mapsforge.map.layer.cache.TileCache;
import org.mapsforge.map.layer.overlay.Polyline;
import org.mapsforge.map.layer.renderer.TileRendererLayer;

import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;

/**
 * Shows the offline maps in a mapsforge {@link MapView}.
 */
final class MapsforgeMapBackend implements MapBackend {
    private final Context mContext;
    private final MapView mapView;
    private final MapDataLoader mapDataLoader;
    private Polyline polyline;

    private TileRendererLayer tileRendererLayer;
    private boolean tileRenderedAdded;

    private boolean isMapLoaded = false;

    MapsforgeMapBackend(final Context context, final MapView mapView) {
        this.mContext = context;
        this.mapView = mapView;
        this.mapDataLoader = new MapDataLoader(context);
    }

    @Override
    public void loadMaps() {
        if (tileRendererLayer != null) {
            mapView.getLayerManager().getLayers().remove(tileRendererLayer);
            tileRendererLayer.onDestroy();
            tileRendererLayer.getTileCache().purge();
            tileRendererLayer = null;
        }

        mapView.getModel().displayModel.setBackgroundColor(MaterialColors.getColor(mapView, android.R.attr.colorBackground));

        isMapLoaded = false;

        AndroidGraphicFactory.createInstance(GBApplication.app());

        final MapLoadResult loadResult = mapDataLoader.loadMultiMapDataStore();
        isMapLoaded = loadResult.getAnyLoaded();

        final TileCache tileCache = AndroidUtil.createTileCache(
                mContext,
                "mapcache",
                mapView.getModel().displayModel.getTileSize(),
                1f,
                mapView.getModel().frameBufferModel.getOverdrawFactor()
        );

        tileRendererLayer = new TileRendererLayer(
                tileCache,
                loadResult.getDataStore(),
                mapView.getModel().mapViewPosition,
                true,
                false,
                false,
                AndroidGraphicFactory.INSTANCE
        );

        tileRendererLayer.setXmlRenderTheme(mapDataLoader.resolveTheme());
        // Do not add the tile renderer layer before setting the bounding box in setTrack,
        // otherwise we load the entire map to memory and might crash with OOM
        if (tileRenderedAdded) {
            mapView.getLayerManager().getLayers().add(0, tileRendererLayer);
        }
    }

    @Override
    public boolean isMapLoaded() {
        return isMapLoaded;
    }

    @Override
    public void onDestroy() {
        if (polyline != null) {
            mapView.getLayerManager().getLayers().remove(polyline);
            polyline.onDestroy();
            polyline = null;
        }

        if (tileRendererLayer != null) {
            if (tileRenderedAdded) {
                mapView.getLayerManager().getLayers().remove(tileRendererLayer);
            }
            tileRendererLayer.onDestroy();
            tileRendererLayer.getTileCache().purge();
            tileRendererLayer = null;
        }

        isMapLoaded = false;
    }

    @Override
    public void setTrackPoints(final List<LatLong> points) {
        if (polyline == null) {
            final Paint paint = AndroidGraphicFactory.INSTANCE.createPaint();
            final int trackColor = mapDataLoader.resolveTrackColor();
            paint.setColor(trackColor);
            paint.setStrokeWidth(MapsManager.TRACK_WIDTH);
            paint.setStyle(Style.STROKE);

            polyline = new Polyline(paint, AndroidGraphicFactory.INSTANCE);
            mapView.addLayer(polyline);
        }
        polyline.setPoints(points);
    }

    @Override
    public void setBoundingBox(final BoundingBox boundingBox) {
        mapView.setCenter(boundingBox.getCenterPoint());

        final byte zoom = LatLongUtils.zoomForBounds(
                new Dimension(mapView.getWidth(), mapView.getHeight()),
                boundingBox,
                mapView.getModel().displayModel.getTileSize()
        );
        mapView.setZoomLevel(zoom);

        addTileRendererLayer();
    }

    @Override
    public void setCenter(final LatLong center, final byte zoom) {
        mapView.setCenter(center);
        mapView.setZoomLevel(zoom);

        addTileRendererLayer();
    }

    @Nullable
    @Override
    public BoundingBox getMapBounds() {
        if (!isMapLoaded || tileRendererLayer == null) {
            return null;
        }
        return tileRendererLayer.getMapDataStore().boundingBox();
    }

    private void addTileRendererLayer() {
        if (!tileRenderedAdded) {
            mapView.getLayerManager().getLayers().add(0, tileRendererLayer);
            tileRenderedAdded = true;
        }
    }

    @Override
    public void reload() {
        if (polyline != null) {
            final int trackColor = mapDataLoader.resolveTrackColor();
            polyline.getPaintStroke().setColor(trackColor);
            polyline.requestRedraw();
        }

        loadMaps();
    }
}
