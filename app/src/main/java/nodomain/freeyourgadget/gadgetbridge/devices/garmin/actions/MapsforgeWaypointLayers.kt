package nodomain.freeyourgadget.gadgetbridge.devices.garmin.actions

import android.content.Context
import androidx.appcompat.content.res.AppCompatResources
import nodomain.freeyourgadget.gadgetbridge.R
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.layer.overlay.FixedPixelCircle
import org.mapsforge.map.layer.overlay.Marker
import kotlin.math.abs

/**
 * [WaypointMapLayers] for the mapsforge map. Create it after MapsManager.loadMaps, which creates
 * the AndroidGraphicFactory instance.
 */
internal class MapsforgeWaypointLayers(
    context: Context,
    private val mapView: MapView,
    locationColor: Int,
    minZoom: Byte,
) : WaypointMapLayers {
    private val accuracyCircle: Circle
    private val headingCone: HeadingLayer
    private val locationDot: FixedPixelCircle
    private val marker: Marker

    private var location: LatLong? = null
    private var heading: Float? = null

    init {
        mapView.setBuiltInZoomControls(false)
        // Avoid OOM by zooming too far
        mapView.setZoomLevelMin(minZoom)

        val factory = AndroidGraphicFactory.INSTANCE
        val density = context.resources.displayMetrics.density

        val accuracyFill = factory.createPaint().apply {
            color = locationColor and 0x00FFFFFF or 0x30000000
            setStyle(Style.FILL)
        }
        val accuracyStroke = factory.createPaint().apply {
            color = locationColor and 0x00FFFFFF or 0x80000000.toInt()
            strokeWidth = density
            setStyle(Style.STROKE)
        }
        accuracyCircle = Circle(ORIGIN, 0f, accuracyFill, accuracyStroke).apply { isVisible = false }

        val dotFill = factory.createPaint().apply {
            color = locationColor
            setStyle(Style.FILL)
        }
        val dotStroke = factory.createPaint().apply {
            color = 0xFFFFFFFF.toInt()
            strokeWidth = 2 * density
            setStyle(Style.STROKE)
        }
        // The layer multiplies the radius by the display scale factor
        locationDot = FixedPixelCircle(ORIGIN, DOT_RADIUS, dotFill, dotStroke).apply { isVisible = false }

        val headingFill = factory.createPaint().apply {
            color = locationColor and 0x00FFFFFF or 0x50000000
            setStyle(Style.FILL)
        }
        headingCone = HeadingLayer(headingFill).apply { isVisible = false }

        val drawable = AppCompatResources.getDrawable(context, R.drawable.waypoint_marker)!!
        val bitmap = AndroidGraphicFactory.convertToBitmap(drawable)
        // Moves the tip of the pin, to the position
        marker = Marker(ORIGIN, bitmap, 0, -bitmap.height * 5 / 12).apply { isVisible = false }

        mapView.addLayer(accuracyCircle)
        mapView.addLayer(headingCone)
        mapView.addLayer(locationDot)
        mapView.addLayer(marker)
    }

    override fun setLocation(latLong: LatLong, accuracy: Float?) {
        location = latLong
        accuracyCircle.setLatLong(latLong)
        accuracyCircle.radius = accuracy ?: 0f
        accuracyCircle.isVisible = accuracy != null
        locationDot.setLatLong(latLong)
        locationDot.isVisible = true
        heading?.let { headingCone.update(latLong, it) }
        accuracyCircle.requestRedraw()
    }

    override fun setHeading(heading: Float?) {
        this.heading = heading
        if (heading == null) {
            headingCone.isVisible = false
            headingCone.requestRedraw()
            return
        }
        val location = location ?: return
        headingCone.update(location, heading)
        headingCone.isVisible = true
        headingCone.requestRedraw()
    }

    override fun showMarker(latLong: LatLong) {
        marker.latLong = latLong
        marker.isVisible = true
        marker.requestRedraw()
    }

    override fun hideMarker() {
        marker.isVisible = false
        marker.requestRedraw()
    }

    override fun markerTouchOffset(marker: LatLong, x: Float, y: Float): Pair<Double, Double>? {
        val markerPoint = mapView.mapViewProjection.toPixels(marker) ?: return null
        val bitmap = this.marker.bitmap
        val centerY = markerPoint.y + this.marker.verticalOffset
        if (abs(x - markerPoint.x) <= bitmap.width / 2.0
            && abs(y - centerY) <= bitmap.height / 2.0
        ) {
            return Pair(markerPoint.x - x, markerPoint.y - y)
        }
        return null
    }

    override fun fromScreen(x: Double, y: Double): LatLong? {
        return try {
            mapView.mapViewProjection.fromPixels(x, y)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun isOnScreen(latLong: LatLong): Boolean {
        return mapView.boundingBox.contains(latLong)
    }

    override fun moveTo(latLong: LatLong) {
        mapView.setCenter(latLong)
    }

    companion object {
        private val ORIGIN = LatLong(0.0, 0.0)
        private const val DOT_RADIUS = 6f
    }
}
