package nodomain.freeyourgadget.gadgetbridge.devices.garmin.actions

import android.content.Context
import androidx.appcompat.content.res.AppCompatResources
import nodomain.freeyourgadget.gadgetbridge.R
import org.mapsforge.core.model.LatLong
import org.oscim.android.MapView
import org.oscim.android.canvas.AndroidGraphics
import org.oscim.core.GeoPoint
import org.oscim.core.Point
import org.oscim.layers.LocationLayer
import org.oscim.layers.marker.ItemizedLayer
import org.oscim.layers.marker.MarkerItem
import org.oscim.layers.marker.MarkerSymbol
import org.oscim.renderer.LocationCallback
import kotlin.math.abs

/**
 * [WaypointMapLayers] for the VTM map: the LocationLayer draws the location, the accuracy and
 * the heading, an ItemizedLayer the pin.
 */
internal class VtmWaypointLayers(
    context: Context,
    private val mapView: MapView,
    locationColor: Int,
    minZoom: Byte,
) : WaypointMapLayers {
    private val map = mapView.map()
    private val locationLayer: LocationLayer
    private val markerLayer: ItemizedLayer
    private val markerSymbol: MarkerSymbol

    private var hasLocation = false
    private var heading: Float? = null

    init {
        map.eventLayer.enableRotation(false)
        map.eventLayer.enableTilt(false)
        map.viewport().minZoomLevel = minZoom.toInt()

        locationLayer = LocationLayer(map).apply {
            locationRenderer.setColor(locationColor)
            locationRenderer.setCallback(object : LocationCallback {
                override fun hasRotation(): Boolean = heading != null

                override fun getRotation(): Float = heading ?: 0f
            })
            isEnabled = false
        }

        val drawable = AppCompatResources.getDrawable(context, R.drawable.waypoint_marker)!!
        // The tip of the pin is at 11/12 of its height
        markerSymbol = MarkerSymbol(AndroidGraphics.drawableToBitmap(drawable), 0.5f, 11f / 12f)
        markerLayer = ItemizedLayer(map, markerSymbol)

        map.layers().add(locationLayer)
        map.layers().add(markerLayer)
    }

    override fun setLocation(latLong: LatLong, accuracy: Float?) {
        locationLayer.setPosition(latLong.latitude, latLong.longitude, accuracy ?: 0f)
        locationLayer.isEnabled = true
        hasLocation = true
        map.updateMap(true)
    }

    override fun setHeading(heading: Float?) {
        this.heading = heading
        if (heading == null || hasLocation) {
            map.updateMap(true)
        }
    }

    override fun showMarker(latLong: LatLong) {
        markerLayer.removeAllItems(false)
        markerLayer.addItem(MarkerItem(null, null, GeoPoint(latLong.latitude, latLong.longitude)))
        map.updateMap(true)
    }

    override fun hideMarker() {
        markerLayer.removeAllItems()
        map.updateMap(true)
    }

    override fun markerTouchOffset(marker: LatLong, x: Float, y: Float): Pair<Double, Double>? {
        val markerPoint = toScreen(marker)
        val bitmap = markerSymbol.bitmap
        // The hotspot is at 11/12 of the height, so most of the pin is above it
        if (abs(x - markerPoint.x) <= bitmap.width / 2.0
            && y <= markerPoint.y + bitmap.height / 12.0
            && y >= markerPoint.y - bitmap.height * 11.0 / 12.0
        ) {
            return Pair(markerPoint.x - x, markerPoint.y - y)
        }
        return null
    }

    override fun fromScreen(x: Double, y: Double): LatLong {
        val geoPoint = map.viewport().fromScreenPoint(x.toFloat(), y.toFloat())
        return LatLong(geoPoint.latitude, geoPoint.longitude)
    }

    override fun isOnScreen(latLong: LatLong): Boolean {
        val point = toScreen(latLong)
        return point.x >= 0 && point.y >= 0 && point.x <= mapView.width && point.y <= mapView.height
    }

    override fun moveTo(latLong: LatLong) {
        val position = map.mapPosition
        position.setPosition(latLong.latitude, latLong.longitude)
        map.setMapPosition(position)
    }

    /** Screen position of a point, in view pixels from the top left corner. */
    private fun toScreen(latLong: LatLong): Point {
        val point = Point()
        map.viewport().toScreenPoint(GeoPoint(latLong.latitude, latLong.longitude), false, point)
        return point
    }
}
