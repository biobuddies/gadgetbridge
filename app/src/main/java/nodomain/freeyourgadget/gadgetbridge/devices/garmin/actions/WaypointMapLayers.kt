package nodomain.freeyourgadget.gadgetbridge.devices.garmin.actions

import org.mapsforge.core.model.LatLong

/**
 * What [WaypointMapController] draws on the map: the current location with its accuracy and
 * heading, and the waypoint pin. Implemented for mapsforge and for VTM.
 */
internal interface WaypointMapLayers {
    /** Shows the current location, with its accuracy in meters when known. */
    fun setLocation(latLong: LatLong, accuracy: Float?)

    /** Shows the heading in degrees from true north at the current location, or hides it. */
    fun setHeading(heading: Float?)

    fun showMarker(latLong: LatLong)

    fun hideMarker()

    /**
     * When the screen point (view pixels) is on the pin at [marker], returns the offset from
     * it to the position of the pin, so a drag keeps the pin under the finger. Otherwise null.
     */
    fun markerTouchOffset(marker: LatLong, x: Float, y: Float): Pair<Double, Double>?

    /** Position at the screen point, in view pixels, or null when outside the map. */
    fun fromScreen(x: Double, y: Double): LatLong?

    fun isOnScreen(latLong: LatLong): Boolean

    /** Moves the view to the position, at the same zoom. */
    fun moveTo(latLong: LatLong)
}
