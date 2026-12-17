/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved.
 */
package cs.csss.project;

import java.util.ArrayList;
import java.util.List;

import net.ss.tiles.Terrain;
import net.ss.tiles.TileGroup;

/**
 * A tile set being authored: artboards used as tiles, picker groups, terrains, and the settings it is exported with as a {@code .ctst}
 * file (CTST spec §3).
 *
 * <p>
 * 	<b>Size rule:</b> every tile's width and height are whole multiples of the smallest tile's, per axis (CTST spec §3.3).
 * </p>
 * <p>
 * 	<b>Tile IDs</b> are given when tiles are added and never given again, even after a tile is removed, so exported sets keep meaning the
 * 	same thing to levels made with them.
 * </p>
 * <p>
 * 	Being in a tile set doesn't change anything about an artboard: it stays on the canvas, and may also be a tile of other sets.
 * </p>
 * <p>
 * 	Groups and terrains are immutable values replaced whole when they change, so undo keeps the old lists (see {@link Snapshot}).
 * </p>
 */
public class TileSet extends ArtboardSet<EnvironmentTile> {

	private volatile EnvironmentTile selected = null;
	private int nextTileId = 1;
	private volatile List<TileGroup> groups = List.of();
	private volatile List<Terrain> terrains = List.of();

	//how the set was last exported, prefilling the export dialog
	private String exportSetId = "" , exportFolder = "";
	private long exportRevision = 0;
	private boolean exportIndexed = false;

	/**
	 * Creates an empty tile set.
	 *
	 * @param name name of the tile set
	 */
	public TileSet(String name) {

		super(name);

	}

	/** @return how many tiles the set has */
	public int numberTiles() {

		return frames.size();

	}

	/**
	 * @param index a tile's position
	 * @return the tile
	 */
	public EnvironmentTile tile(int index) {

		return frames.get(index);

	}

	/**
	 * @param id a tile ID
	 * @return the tile with that ID, or {@code null}
	 */
	public EnvironmentTile tileById(int id) {

		for(int i = 0 , number = frames.size() ; i < number ; i++) if(frames.get(i).id() == id) return frames.get(i);
		return null;

	}

	/** @return the smallest tile width, the set's cell width, or 0 while the set is empty */
	public int cellWidth() {

		int smallest = 0;
		for(int i = 0 , number = frames.size() ; i < number ; i++) {

			int width = frames.get(i).width();
			if(smallest == 0 || width < smallest) smallest = width;

		}

		return smallest;

	}

	/** @return the smallest tile height, the set's cell height, or 0 while the set is empty */
	public int cellHeight() {

		int smallest = 0;
		for(int i = 0 , number = frames.size() ; i < number ; i++) {

			int height = frames.get(i).height();
			if(smallest == 0 || height < smallest) smallest = height;

		}

		return smallest;

	}

	/**
	 * Returns whether a tile of a size can join this set: after it joins, every tile must still be a whole multiple of the smallest, per axis.
	 *
	 * @param width the tile's width
	 * @param height the tile's height
	 * @return Whether the size fits.
	 */
	public boolean acceptsSize(int width , int height) {

		return fitsWith(width , height , cellWidth() , cellHeight());

	}

	/**
	 * Returns whether a tile of a size fits alongside tiles whose smallest size is the given one (0 for none), by the size rule.
	 *
	 * @param width the tile's width
	 * @param height the tile's height
	 * @param cellWidth the smallest width of the other tiles, or 0
	 * @param cellHeight the smallest height of the other tiles, or 0
	 * @return Whether every tile would be a whole multiple of the new smallest size.
	 */
	public boolean fitsWith(int width , int height , int cellWidth , int cellHeight) {

		if(width <= 0 || height <= 0) return false;
		if(cellWidth == 0) return true;
		int newWidth = Math.min(width , cellWidth) , newHeight = Math.min(height , cellHeight);
		if(width % newWidth != 0 || height % newHeight != 0) return false;
		for(int i = 0 , number = frames.size() ; i < number ; i++) if(frames.get(i).width() % newWidth != 0 || frames.get(i).height() % newHeight != 0) return false;
		return true;

	}

	/**
	 * Returns whether {@code artboard} is a tile of this set.
	 *
	 * @param artboard an artboard, which isn't a shallow copy
	 * @return Whether {@code artboard} is a tile of this set.
	 */
	public boolean contains(Artboard artboard) {

		for(int i = 0 , number = frames.size() ; i < number ; i++) if(frames.get(i).board() == artboard) return true;
		return false;

	}

	/**
	 * Adds a tile at the end of this set, giving it the next tile ID if it has none, and selects it if nothing is selected.
	 *
	 * @param tile a tile
	 */
	public void addTile(EnvironmentTile tile) {

		if(tile.id() == 0) tile.id(nextTileId++);
		else nextTileId = Math.max(nextTileId , tile.id() + 1);
		frames.add(tile);
		if(selected == null) selected = tile;

	}

	/**
	 * Removes a tile, selecting the tile that takes its place or the one before it if it was selected. Groups and terrains are left as
	 * they are; see {@link #withoutTile}.
	 *
	 * @param tile a tile of this set
	 * @return The index the tile was at.
	 */
	public int removeTile(EnvironmentTile tile) {

		int index = frames.indexOf(tile);
		frames.remove(index);
		if(selected == tile) selected = frames.isEmpty() ? null : frames.get(Math.min(index , frames.size() - 1));
		return index;

	}

	/**
	 * Puts back a tile that was removed.
	 *
	 * @param index the index the tile was at
	 * @param tile the tile
	 * @param select whether to select the tile
	 */
	public void restoreTile(int index , EnvironmentTile tile , boolean select) {

		frames.add(index , tile);
		if(select || selected == null) selected = tile;

	}

	/**
	 * Removes a tile's entries from the groups and terrains, as removing it from the set needs. Empty groups and terrains are dropped.
	 *
	 * @param tileId the tile's ID
	 */
	public void withoutTile(int tileId) {

		List<TileGroup> keptGroups = new ArrayList<>();
		for(TileGroup group : groups) {

			List<TileGroup.Entry> entries = new ArrayList<>(group.entries());
			entries.removeIf(entry -> entry.tileId() == tileId);
			if(!entries.isEmpty()) keptGroups.add(new TileGroup(group.name() , group.columns() , group.rows() , entries));

		}

		List<Terrain> keptTerrains = new ArrayList<>();
		for(Terrain terrain : terrains) {

			List<Terrain.TerrainTile> tiles = new ArrayList<>(terrain.tiles());
			tiles.removeIf(tile -> tile.tileId() == tileId);
			keptTerrains.add(new Terrain(terrain.id() , terrain.name() , terrain.color() , terrain.tileWidth() , terrain.tileHeight() , tiles));

		}

		groups = List.copyOf(keptGroups);
		terrains = List.copyOf(keptTerrains);

	}

	/** @return the selected tile, or {@code null} */
	public EnvironmentTile selectedTile() {

		return selected;

	}

	/** @param tile a tile of this set, or {@code null} */
	public void selectedTile(EnvironmentTile tile) {

		selected = tile;

	}

	/** @return the picker groups, in the order a picker shows them */
	public List<TileGroup> groups() {

		return groups;

	}

	/** @param groups the picker groups */
	public void groups(List<TileGroup> groups) {

		this.groups = List.copyOf(groups);

	}

	/** @return the terrains, in increasing ID order; a terrain may have no tiles while it is being authored */
	public List<Terrain> terrains() {

		return terrains;

	}

	/** @param terrains the terrains */
	public void terrains(List<Terrain> terrains) {

		List<Terrain> sorted = new ArrayList<>(terrains);
		sorted.sort((a , b) -> Integer.compare(a.id() , b.id()));
		this.terrains = List.copyOf(sorted);

	}

	/**
	 * @param id a terrain ID
	 * @return the terrain, or {@code null}
	 */
	public Terrain terrain(int id) {

		for(Terrain terrain : terrains) if(terrain.id() == id) return terrain;
		return null;

	}

	/** @return the next tile ID this set gives */
	public int nextTileId() {

		return nextTileId;

	}

	/** @param next the next tile ID to give, for loading */
	public void nextTileId(int next) {

		nextTileId = Math.max(next , 1);

	}

	/** @return the set ID it was last exported with, or empty */
	public String exportSetId() {

		return exportSetId;

	}

	/** @return the folder it was last exported to, or empty */
	public String exportFolder() {

		return exportFolder;

	}

	/** @return the revision it was last exported with */
	public long exportRevision() {

		return exportRevision;

	}

	/** @return whether its art was last exported as indices and a palette */
	public boolean exportIndexed() {

		return exportIndexed;

	}

	/**
	 * Remembers how the set was exported.
	 *
	 * @param setId the set ID
	 * @param folder the folder
	 * @param revision the revision
	 * @param indexed whether the art was indices and a palette
	 */
	public void exported(String setId , String folder , long revision , boolean indexed) {

		exportSetId = setId;
		exportFolder = folder;
		exportRevision = revision;
		exportIndexed = indexed;

	}

	/**
	 * Returns everything about this set that authoring changes, for undo.
	 *
	 * @return the snapshot
	 */
	public Snapshot snapshot() {

		return new Snapshot(List.copyOf(frames) , groups , terrains , selected);

	}

	/**
	 * Puts back a snapshot.
	 *
	 * @param snapshot what {@link #snapshot()} gave
	 */
	public void restore(Snapshot snapshot) {

		frames.clear();
		frames.addAll(snapshot.tiles);
		groups = snapshot.groups;
		terrains = snapshot.terrains;
		selected = snapshot.selected;

	}

	/**
	 * Everything about a set that authoring changes: its tiles, groups, terrains and selection.
	 *
	 * @param tiles the tiles
	 * @param groups the groups
	 * @param terrains the terrains
	 * @param selected the selected tile
	 */
	public record Snapshot(List<EnvironmentTile> tiles , List<TileGroup> groups , List<Terrain> terrains , EnvironmentTile selected) {}

	@Override protected EnvironmentTile newPosition(Artboard artboard) {

		return new EnvironmentTile(artboard);

	}

}
