package nodomain.freeyourgadget.gadgetbridge.util.maps

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/**
 * Map view for the layouts: holds a mapsforge MapView, or a VTM (OpenGL) MapView when
 * [MapsManager.PREF_USE_VTM] is enabled. The choice is made once, when the view is created.
 *
 * Use it through [MapsManager]; [mapsforgeView] and [vtmView] are for the code that adds its own
 * layers, and only the one in use is set.
 */
class GBMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** True when VTM draws the map, false for mapsforge. */
    val isVtm: Boolean = !isInEditMode && MapsManager.isVtmEnabled()

    val mapsforgeView: org.mapsforge.map.android.view.MapView?
    val vtmView: org.oscim.android.MapView?

    /** The view that draws the map and receives the touch events. */
    val mapView: View

    init {
        if (isVtm) {
            val view = org.oscim.android.MapView(context)
            vtmView = view
            mapsforgeView = null
            mapView = view
        } else {
            val view = org.mapsforge.map.android.view.MapView(context)
            mapsforgeView = view
            vtmView = null
            mapView = view
        }
        addView(mapView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** True when the setting changed since this view was created. */
    val isOutdated: Boolean
        get() = !isInEditMode && isVtm != MapsManager.isVtmEnabled()

    /** Shows or hides the mapsforge zoom buttons. VTM has none. */
    fun setBuiltInZoomControls(enabled: Boolean) {
        mapsforgeView?.setBuiltInZoomControls(enabled)
    }

    /** The map view handles the touch events, so the listener goes to it. */
    override fun setOnTouchListener(listener: OnTouchListener?) {
        mapView.setOnTouchListener(listener)
    }

    fun onResume() {
        vtmView?.onResume()
    }

    fun onPause() {
        vtmView?.onPause()
    }

    fun onDestroy() {
        vtmView?.onDestroy()
    }
}
