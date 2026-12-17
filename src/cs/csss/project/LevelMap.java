/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved.
 */
package cs.csss.project;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.Logging;
import net.ss.tiles.LoadedTileSet;
import net.ss.tiles.Tile;
import net.ss.tiles.map.CellInfo;
import net.ss.tiles.map.EditBatch;
import net.ss.tiles.map.EditCodec;
import net.ss.tiles.map.TileLayer;
import net.ss.tiles.map.TileMap;

/**
 * A level built from loaded tile sets on an artboard: a STEEL's Tiles {@link TileMap} whose tiles are drawn into the artboard's visual
 * layers as {@link TilePlacement}s, so painting over them, thumbnails, exports and undo of paint work as for any pixels.
 *
 * <p>
 * 	<b>Coordinates:</b> map cell (0 , 0) is at the artboard's top-left pixel, and rows grow downward, as in STEEL's Tiles. A tile anchored at
 * 	column {@code c} and row {@code r} of a layer with cells {@code w × h} covers artboard pixels from {@code c × w} on the left, and its top
 * 	row is {@code r × h} pixels below the artboard's top.
 * </p>
 * <p>
 * 	<b>Bindings:</b> each map layer draws into one of the artboard's visual layers, the one active when the map layer was made. Several map
 * 	layers may share a visual layer; tiles drawn later are on top.
 * </p>
 * <p>
 * 	The map changes only through {@link TileMap#apply}, which tells this object, which then draws or takes out tiles. Everything runs on
 * 	the render thread.
 * </p>
 */
public final class LevelMap implements TileMap.Listener {

	private record Placed(TilePlacement placement , int slot , int tileId) {}

	private final CSSSProject project;
	private final Artboard artboard;
	private final TileMap map;
	private final Map<Integer , VisualLayer> bindings = new HashMap<>();
	private final Map<Integer , Map<Long , Placed>> placed = new HashMap<>();
	private final CellInfo info = new CellInfo();

	/**
	 * Makes an empty level on an artboard.
	 *
	 * @param project the project, whose tile library the level's sets come from
	 * @param artboard the artboard, which isn't a shallow copy
	 * @param levelSeed the level's seed for terrain picks
	 */
	public LevelMap(CSSSProject project , Artboard artboard , long levelSeed) {

		this.project = project;
		this.artboard = artboard;
		map = new TileMap(project.tileLibrary().sets() , levelSeed);
		map.addListener(this);

	}

	/** @return the map */
	public TileMap map() {

		return map;

	}

	/** @return the artboard the level is on */
	public Artboard artboard() {

		return artboard;

	}

	/**
	 * @param layerId a map layer's ID
	 * @return the visual layer it draws into, or {@code null}
	 */
	public VisualLayer binding(int layerId) {

		return bindings.get(layerId);

	}

	/**
	 * Makes a map layer draw into a visual layer of the artboard, drawing its tiles there again.
	 *
	 * @param layerId a map layer's ID
	 * @param layer a visual layer of the artboard
	 */
	@RenderThreadOnly public void bind(int layerId , VisualLayer layer) {

		Map<Long , Placed> tiles = placed.remove(layerId);
		if(tiles != null) for(Placed x : tiles.values()) project.removeTilePlacement(x.placement);
		bindings.put(layerId , layer);
		TileLayer mapLayer = map.layer(layerId);
		if(mapLayer != null) mapLayer.forEachTile((x , y , slot , tileId , _) -> place(mapLayer , x , y , slot , tileId));

	}

	/**
	 * Returns how many cells of a layer fit across and down the artboard, for the brush's bounds.
	 *
	 * @param layer a layer of the map
	 * @return {@code {columns , rows}}
	 */
	public int[] cells(TileLayer layer) {

		return new int[] {artboard.width() / layer.cellWidth() , artboard.height() / layer.cellHeight()};

	}

	// ---- keeping placements in step with the map ----

	private static long key(int x , int y) {

		return (long)x << 32 | Integer.toUnsignedLong(y);

	}

	@RenderThreadOnly @Override public void tilesChanged(TileLayer layer , int minX , int minY , int maxX , int maxY) {

		Map<Long , Placed> tiles = placed.computeIfAbsent(layer.id() , _ -> new HashMap<>());
		//take out what the map no longer has here
		for(Iterator<Map.Entry<Long , Placed>> i = tiles.entrySet().iterator() ; i.hasNext() ;) {

			Map.Entry<Long , Placed> entry = i.next();
			int x = (int)(entry.getKey() >> 32) , y = (int)(long)entry.getKey();
			if(x < minX || x > maxX || y < minY || y > maxY) continue;
			Placed was = entry.getValue();
			boolean same = layer.isAnchor(x , y) && layer.tileAt(x , y , info) && info.slot() == was.slot && info.tileId() == was.tileId;
			if(same) continue;
			project.removeTilePlacement(was.placement);
			i.remove();

		}

		//and put in what it has now
		layer.forEachTile(minX , minY , maxX , maxY , (x , y , slot , tileId , _) -> {

			if(!tiles.containsKey(key(x , y))) place(layer , x , y , slot , tileId);

		});

	}

	@RenderThreadOnly @Override public void layersChanged() {

		//new layers draw into the artboard's active visual layer, or its first one
		for(TileLayer layer : map.layers()) if(!bindings.containsKey(layer.id())) {

			VisualLayer target = artboard.isActiveLayerVisual() ? (VisualLayer)artboard.activeLayer() : artboard.getVisualLayer(0);
			bindings.put(layer.id() , target);

		}

		//removed layers' tiles were removed before them
		bindings.keySet().removeIf(id -> map.layer(id) == null);
		placed.keySet().removeIf(id -> map.layer(id) == null);

	}

	@RenderThreadOnly private void place(TileLayer layer , int x , int y , int slot , int tileId) {

		VisualLayer target = bindings.get(layer.id());
		LoadedTileSet set = layer.set(slot);
		TileLibrary.Entry entry = set == null ? null : project.tileLibrary().entry(set);
		TilePixels pixels = entry == null ? null : entry.pixels(tileId);
		if(target == null || pixels == null || !artboard.hasLayer(target)) return;
		Tile tile = set.set().tile(tileId);
		int left = x * layer.cellWidth() , bottom = artboard.height() - y * layer.cellHeight() - tile.height();
		TilePlacement placement = new TilePlacement(pixels , artboard , target , left , bottom);
		project.addTilePlacement(placement);
		placed.computeIfAbsent(layer.id() , _ -> new HashMap<>()).put(key(x , y) , new Placed(placement , slot , tileId));

	}

	/**
	 * Takes out every tile this level drew, for when the level is taken off its artboard. The map keeps its content.
	 */
	@RenderThreadOnly public void withdrawAll() {

		for(Map<Long , Placed> tiles : placed.values()) for(Placed x : tiles.values()) project.removeTilePlacement(x.placement);
		placed.clear();

	}

	/**
	 * Draws every tile of the map again, for when the level is put back on its artboard.
	 */
	@RenderThreadOnly public void drawAll() {

		withdrawAll();
		for(TileLayer layer : map.layers()) layer.forEachTile((x , y , slot , tileId , _) -> place(layer , x , y , slot , tileId));

	}

	// ---- saving ----

	/**
	 * A level as it is saved: the map's content as encoded edits, and each map layer's visual layer by name.
	 *
	 * @param levelSeed the level's seed
	 * @param content {@link EditCodec#encode} of {@link TileMap#contentBatch()}
	 * @param layerIds map layer IDs
	 * @param visualLayers the name of the visual layer each draws into, in the same order
	 */
	public record Saved(long levelSeed , byte[] content , int[] layerIds , String[] visualLayers) {}

	/**
	 * @return this level as it is saved
	 */
	public Saved save() {

		List<Integer> ids = new ArrayList<>(bindings.keySet());
		int[] layerIds = new int[ids.size()];
		String[] names = new String[ids.size()];
		for(int i = 0 ; i < layerIds.length ; i++) {

			layerIds[i] = ids.get(i);
			names[i] = bindings.get(ids.get(i)).name;

		}

		return new Saved(map.levelSeed() , EditCodec.encode(map.contentBatch()) , layerIds , names);

	}

	/**
	 * Makes a level from what {@link #save()} gave, on an artboard of the project, and draws its tiles. Tiles of sets that aren't loaded,
	 * and layers whose visual layer is gone, are skipped and logged.
	 *
	 * @param project the project
	 * @param artboard the artboard
	 * @param saved the saved level
	 * @return the level
	 */
	@RenderThreadOnly public static LevelMap load(CSSSProject project , Artboard artboard , Saved saved) {

		LevelMap level = new LevelMap(project , artboard , saved.levelSeed());
		for(int i = 0 ; i < saved.layerIds().length ; i++) {

			VisualLayer layer = artboard.getVisualLayer(saved.visualLayers()[i]);
			if(layer != null) level.bindings.put(saved.layerIds()[i] , layer);

		}

		try {

			level.map.apply(EditCodec.decode(saved.content()));

		} catch(RuntimeException e) {

			Logging.syserrln("The level on " + artboard.name() + " couldn't be loaded: " + e.getMessage());

		}

		return level;

	}

	/**
	 * Copies this level onto a deep copy of its artboard, binding to the copy's visual layers of the same names.
	 *
	 * @param copy the copy
	 * @return the copied level
	 */
	@RenderThreadOnly public LevelMap copyTo(Artboard copy) {

		Saved saved = save();
		return load(project , copy , saved);

	}

	/**
	 * Applies a batch to the map, logging instead of throwing if it doesn't fit, which only a bug could cause.
	 *
	 * @param batch the batch
	 * @return whether it applied
	 */
	@RenderThreadOnly public boolean apply(EditBatch batch) {

		try {

			map.apply(batch);
			return true;

		} catch(RuntimeException e) {

			Logging.syserrln("A tile map edit didn't apply on " + artboard.name() + ": " + e.getMessage());
			return false;

		}

	}

}
