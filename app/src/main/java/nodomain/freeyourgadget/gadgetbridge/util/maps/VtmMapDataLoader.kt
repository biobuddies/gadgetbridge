package nodomain.freeyourgadget.gadgetbridge.util.maps

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import org.mapsforge.map.rendertheme.XmlRenderTheme
import org.oscim.theme.ThemeFile
import org.oscim.theme.XmlRenderThemeMenuCallback
import org.oscim.theme.XmlThemeResourceProvider
import org.oscim.tiling.source.mapfile.MapFileTileSource
import org.oscim.tiling.source.mapfile.MultiMapFileTileSource
import org.slf4j.LoggerFactory
import java.io.FileInputStream
import java.io.InputStream

/**
 * VTM counterpart of [MapDataLoader]: loads the .map files from the maps folder as a VTM
 * tile source, and exposes the configured mapsforge render theme as a VTM [ThemeFile].
 *
 * VTM reads mapsforge render themes natively, so the bundled and the user-picked themes keep
 * working without conversion.
 */
class VtmMapDataLoader(private val context: Context) {
    private val mapDataLoader = MapDataLoader(context)

    class Result(val tileSource: MultiMapFileTileSource, val anyLoaded: Boolean)

    fun loadTileSource(): Result {
        val tileSource = MultiMapFileTileSource()
        var anyLoaded = false

        val folderUri = GBApplication.getPrefs().getString(MapsManager.PREF_MAPS_FOLDER, "")
        val documentFiles: Array<DocumentFile> = if (folderUri.isNotEmpty()) {
            DocumentFile.fromTreeUri(context, Uri.parse(folderUri))?.listFiles() ?: emptyArray()
        } else {
            emptyArray()
        }

        LOG.debug("Got {} map files", documentFiles.size)

        for (documentFile in documentFiles) {
            if (!documentFile.canRead()) continue
            val name = documentFile.name
            if (name == null || !name.endsWith(".map")) continue

            LOG.debug("Loading {}", name)
            try {
                val inputStream = context.contentResolver.openInputStream(documentFile.uri) as? FileInputStream
                    ?: throw IllegalStateException("Failed to open input stream for $name")
                val mapFileTileSource = MapFileTileSource().apply {
                    setMapFileInputStream(inputStream)
                }
                if (tileSource.add(mapFileTileSource)) {
                    anyLoaded = true
                }
            } catch (e: Exception) {
                LOG.error("Failed to load map file", e)
            }
        }

        return Result(tileSource, anyLoaded)
    }

    fun resolveTheme(): ThemeFile = VtmThemeFile(mapDataLoader.resolveTheme())

    fun resolveDefaultTheme(): ThemeFile = VtmThemeFile(MapTheme.DEFAULT)

    fun resolveTrackColor(): Int = mapDataLoader.resolveTrackColor()

    /** Minimum distance between the icons, in dp. */
    fun resolveIconDistance(): Int = GBApplication.getPrefs()
        .getInt(MapsManager.PREF_VTM_ICON_DISTANCE, MapsManager.VTM_ICON_DISTANCE_DEFAULT)
        .coerceIn(0, MapsManager.VTM_ICON_DISTANCE_MAX)

    /**
     * Exposes a mapsforge [XmlRenderTheme] (bundled or from a zip file) to VTM. Both libraries
     * describe themes with the same methods, only in different packages.
     */
    private class VtmThemeFile(private val theme: XmlRenderTheme) : ThemeFile {
        private var mapsforgeTheme = true
        private var menuCallback: XmlRenderThemeMenuCallback? = null
        private var resourceProvider: XmlThemeResourceProvider? = XmlThemeResourceProvider { relativePath, source ->
            // Zip themes resolve their own files, the rest follows the mapsforge rules
            theme.resourceProvider?.createInputStream(relativePath, source)
                ?: openJarResource(relativePath, source)
        }

        override fun getMenuCallback(): XmlRenderThemeMenuCallback? = menuCallback

        override fun getRelativePathPrefix(): String = theme.relativePathPrefix

        override fun getRenderThemeAsStream(): InputStream = theme.renderThemeAsStream

        override fun getResourceProvider(): XmlThemeResourceProvider? = resourceProvider

        override fun isMapsforgeTheme(): Boolean = mapsforgeTheme

        override fun setMapsforgeTheme(mapsforgeTheme: Boolean) {
            this.mapsforgeTheme = mapsforgeTheme
        }

        override fun setMenuCallback(menuCallback: XmlRenderThemeMenuCallback?) {
            this.menuCallback = menuCallback
        }

        override fun setResourceProvider(resourceProvider: XmlThemeResourceProvider?) {
            this.resourceProvider = resourceProvider
        }
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(VtmMapDataLoader::class.java)

        private const val PREFIX_JAR = "jar:"

        /**
         * The bundled mapsforge themes reference their symbols as "jar:path", which mapsforge
         * loads from the classpath relative to the theme prefix ("/assets/"). VTM does not know
         * that prefix, so resolve it here the same way mapsforge does.
         */
        private fun openJarResource(relativePath: String?, source: String): InputStream? {
            if (!source.startsWith(PREFIX_JAR)) {
                return null
            }
            val path = source.substring(PREFIX_JAR.length)
            val absolute = if (path.startsWith("/")) path else (relativePath ?: "") + path
            return MapTheme::class.java.getResourceAsStream(absolute)
        }
    }
}
