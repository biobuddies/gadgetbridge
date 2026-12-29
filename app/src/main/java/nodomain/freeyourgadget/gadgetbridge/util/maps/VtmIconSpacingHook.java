package nodomain.freeyourgadget.gadgetbridge.util.maps;

import org.oscim.backend.CanvasAdapter;
import org.oscim.core.Tile;
import org.oscim.layers.tile.MapTile;
import org.oscim.layers.tile.vector.labeling.LabelPlacement;
import org.oscim.layers.tile.vector.labeling.LabelTileData;
import org.oscim.layers.tile.vector.labeling.LabelTileLoaderHook;
import org.oscim.renderer.bucket.SymbolItem;
import org.oscim.renderer.bucket.TextItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps a minimum distance on screen between the icons of a VTM map. VTM draws every icon of the
 * render theme, even on top of each other, so in dense areas they hide the map and the track.
 * <p>
 * The icons are thinned out once per tile, when the tile is loaded. Each zoom level has its own
 * tiles and the distance is in screen pixels, so more icons show up while zooming in, and they
 * do not flicker while the map moves.
 */
final class VtmIconSpacingHook extends LabelTileLoaderHook {
    /**
     * Enough for the tiles around any visible tile. Older tiles are forgotten.
     */
    private static final int MAX_TILES = 512;

    /**
     * Priority of the captions that do not set one in the theme. Lower values come first.
     */
    private static final int DEFAULT_PRIORITY = Integer.MAX_VALUE / 2;

    private volatile float minDistance;

    /**
     * Position in the tile of the icons that were kept, to also respect the distance from the
     * icons of the neighbouring tiles. The tiles are loaded from multiple threads.
     */
    private final Map<TileKey, List<IconPosition>> iconsByTile =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<TileKey, List<IconPosition>> eldest) {
                    return size() > MAX_TILES;
                }
            };

    /**
     * @param minDistanceDp the minimum distance between the centers of two icons, 0 to show all
     */
    VtmIconSpacingHook(final float minDistanceDp) {
        reset(minDistanceDp);
    }

    /**
     * Changes the distance and forgets the known icons. To be followed by a reload of the tiles,
     * also needed when the maps or the theme change.
     */
    void reset(final float minDistanceDp) {
        minDistance = minDistanceDp * CanvasAdapter.getScale();
        synchronized (iconsByTile) {
            iconsByTile.clear();
        }
    }

    @Override
    public void complete(final MapTile tile, final boolean success) {
        super.complete(tile, success);

        final LabelTileData labelData = LabelPlacement.getLabels(tile);
        if (!success || labelData == null) {
            return;
        }

        final List<SymbolItem> icons = new ArrayList<>();
        for (final SymbolItem symbol : labelData.symbols) {
            // Symbols along the ways, such as the one-way arrows, are not billboards
            if (symbol.billboard) {
                icons.add(symbol);
            }
        }
        // VTM pushes to the head of the list. Restore the order of the map file, which starts
        // from the icons that are visible from the lowest zoom levels
        Collections.reverse(icons);
        // Icons with a more important caption, such as the train stations, come first
        final Map<IconPosition, Integer> priorities = new HashMap<>();
        for (final TextItem label : labelData.labels) {
            if (label.text.caption) {
                priorities.merge(new IconPosition(label.x, label.y), label.text.priority, Math::min);
            }
        }
        icons.sort(Comparator.comparingInt(icon ->
                priorities.getOrDefault(new IconPosition(icon.x, icon.y), DEFAULT_PRIORITY)));

        synchronized (iconsByTile) {
            final List<IconPosition> occupied = getNeighbourIcons(tile);
            final List<IconPosition> kept = new ArrayList<>();
            for (final SymbolItem icon : icons) {
                if (isFree(icon, occupied)) {
                    final IconPosition position = new IconPosition(icon.x, icon.y);
                    occupied.add(position);
                    kept.add(position);
                } else {
                    removeIcon(labelData, icon);
                }
            }
            iconsByTile.put(new TileKey(tile.tileX, tile.tileY, tile.zoomLevel), kept);
        }
    }

    /**
     * The icons already shown in the tiles around this one, relative to this tile.
     */
    private List<IconPosition> getNeighbourIcons(final MapTile tile) {
        final List<IconPosition> neighbourIcons = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                final List<IconPosition> icons = iconsByTile.get(
                        new TileKey(tile.tileX + dx, tile.tileY + dy, tile.zoomLevel)
                );
                if (icons == null) {
                    continue;
                }
                for (final IconPosition icon : icons) {
                    neighbourIcons.add(new IconPosition(icon.x + dx * Tile.SIZE, icon.y + dy * Tile.SIZE));
                }
            }
        }
        return neighbourIcons;
    }

    private boolean isFree(final SymbolItem icon, final List<IconPosition> occupied) {
        for (final IconPosition other : occupied) {
            final float dx = icon.x - other.x;
            final float dy = icon.y - other.y;
            if (dx * dx + dy * dy < minDistance * minDistance) {
                return false;
            }
        }
        return true;
    }

    /**
     * Removes the icon and its caption, which VTM places on the same point.
     */
    private static void removeIcon(final LabelTileData labelData, final SymbolItem icon) {
        final List<TextItem> captions = new ArrayList<>();
        for (final TextItem label : labelData.labels) {
            if (label.text.caption && label.x == icon.x && label.y == icon.y) {
                captions.add(label);
            }
        }
        for (final TextItem caption : captions) {
            labelData.labels.remove(caption);
        }

        labelData.symbols.remove(icon);
    }

    private record TileKey(int x, int y, int zoom) {
    }

    private record IconPosition(float x, float y) {
    }
}
