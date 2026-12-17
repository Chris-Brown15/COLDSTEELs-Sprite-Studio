package cs.csss.project.io;

import static cs.csss.misc.files.FileOperations.*;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

import cs.csss.editor.LiveObject;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.LevelMap;
import cs.csss.project.TileLibrary;
import cs.csss.project.TileSet;
import cs.csss.editor.line.Line;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;
import cs.csss.project.nvq.NVQBuilder;
import net.ss.tiles.Terrain;
import net.ss.tiles.TileGroup;
import net.steelsoftworks.nvq.NVQFormatException;

/**
 * Extension of {@link CTSP2File} which also saves the layout of the project's palettes: which cells are free, the subregions, the variant
 * palettes, and the palette cells shapes and lines draw with.
 *
 * <p>
 * 	The visual palette is written by {@link CTSPFile} up to its last occupied cell, free cells included, so readers of the older formats
 * 	still put every cell back at its own index. This format then records which of those cells are free.
 * </p>
 */
public class CTSP3File extends CTSP2File {

	/**
	 * Version for the project file.
	 */
	public static final int FILE_VERSION = 20261108;

	/**
	 * The first version that ends with tile sets authored from artboards with tile IDs, groups, terrains and export settings, the loaded
	 * tile sets' files, and each artboard's level. Placed tiles aren't saved: levels draw them when they load.
	 */
	public static final int LEVELS_FILE_VERSION = 20261108;

	/**
	 * The first version that also ends with the project's tile sets and placed tiles. Up to {@link #LEVELS_FILE_VERSION}, sets have a base
	 * size and placed tiles show artboards; those placed tiles load as paint.
	 */
	public static final int TILE_SETS_FILE_VERSION = 20261102;

	/**
	 * The first version that ends with the project's nonvisual data: an NVQ document, then the editor's data about it (see
	 * {@link cs.csss.project.nvq.NVQBuilder}). Older files' nonvisual layers aren't loaded.
	 */
	public static final int NVQ_FILE_VERSION = 20261029;

	/**
	 * The first version that ends with the names of the loose artboards that follow the top row when the artboards are arranged.
	 */
	public static final int APPENDED_ARTBOARDS_FILE_VERSION = 20261031;

	/**
	 * The first version that also ends with the names of the animations that follow the top row.
	 */
	public static final int APPENDED_ANIMATIONS_FILE_VERSION = 20261101;

	/**
	 * The first version whose 0 millisecond frames mean a frame is turned off, as in NVQ. Older files only swap by time or updates, and
	 * their 0 millisecond frames showed for one update.
	 */
	public static final int FRAMES_OFF_AT_ZERO_FILE_VERSION = 20261028;

	/**
	 * The version before swap by updates was removed.
	 */
	public static final int SWAP_BY_UPDATES_FILE_VERSION = 20261027;

	private int fileVersion;

	//the nonvisual data, built before the file is opened for writing, or read from the file
	private byte[] nvqDocument , nvqEditorData;

	private String[] appendedToTopRow = new String[0] , appendedAnimationsToTopRow = new String[0];

	private TileSetChunk[] tileSets = new TileSetChunk[0];
	private TilePlacementChunk[] tilePlacements = new TilePlacementChunk[0];
	private TileLibrary.Source[] tileLibrary = new TileLibrary.Source[0];
	private LevelChunk[] levels = new LevelChunk[0];

	/**
	 * A tile set authored from artboards as it is saved. Files older than {@link #LEVELS_FILE_VERSION} have only names and tiles, with tile
	 * IDs of 0, which are given when the tiles are added.
	 *
	 * @param name name of the tile set
	 * @param tiles names of the artboards that are its tiles
	 * @param tileIds the tiles' IDs, in the same order
	 * @param nextTileId the next tile ID the set gives
	 * @param selected index of the selected tile, or -1
	 * @param groups the picker groups
	 * @param terrains the terrains
	 * @param exportSetId the set ID it was last exported with
	 * @param exportFolder the folder it was last exported to
	 * @param exportRevision the revision it was last exported with
	 * @param exportIndexed whether it was last exported as indices and a palette
	 */
	public record TileSetChunk(
		String name ,
		String[] tiles ,
		int[] tileIds ,
		int nextTileId ,
		int selected ,
		List<TileGroup> groups ,
		List<Terrain> terrains ,
		String exportSetId ,
		String exportFolder ,
		long exportRevision ,
		boolean exportIndexed
	) {}

	/**
	 * An artboard's level as it is saved.
	 *
	 * @param artboard name of the artboard
	 * @param level the level
	 */
	public record LevelChunk(String artboard , LevelMap.Saved level) {}

	/**
	 * A placed tile as it is saved. Only what it refers to is saved, since its pixels are drawn from its source on load.
	 *
	 * @param target name of the artboard it is in
	 * @param layer name of the visual layer it is in
	 * @param source name of the artboard it shows
	 * @param leftX left x index in the target
	 * @param bottomY bottom y index in the target
	 */
	public record TilePlacementChunk(String target , String layer , String source , int leftX , int bottomY) {}

	/**
	 * String written at the beginning of all CTSP3 files.
	 */
	public static final String FILE_NAME = "CTSP3";

	/**
	 * File extension for all CTSP3 files.
	 */
	public static final String FILE_EXTENSION = ".ctsp3";

	//written for an object's cell when it draws with its color
	private static final short NO_CELL = -1;

	/**
	 * A subregion as read from a file.
	 */
	public record SubregionChunk(String name , int leftX , int bottomY , int width , int height) {}

	/**
	 * A palette other than the primary as read from a file: its name, the channel values of its cells up to its last occupied one, and
	 * which cells are occupied as {@link java.util.BitSet#toByteArray()} gives them.
	 */
	public record VariantChunk(String name , byte[] cells , byte[] occupied) {}

	/**
	 * The palette cells the shapes and lines of an artboard draw with, in the order {@link #forEachObjectInSaveOrder} visits them: one value
	 * per line and two per shape, its border then its fill, each {@code y * 256 + x} or -1 for none.
	 */
	public record ObjectCellsChunk(String artboardName , short[] cells) {}

	private byte[] primaryOccupied;
	private String primaryName;
	private SubregionChunk[] subregions;
	private VariantChunk[] variants;
	private int shownIndex;
	private ObjectCellsChunk[] objectCells;

	/**
	 * Calls {@code callback} for every shape and line of {@code artboard} in the order {@link CTSP2File} writes them: ellipses of the
	 * visual then the nonvisual layers, then rectangles, then linear lines, then bezier lines and curves.
	 *
	 * @param artboard an artboard
	 * @param callback code to run for each object
	 */
	public static void forEachObjectInSaveOrder(Artboard artboard , Consumer<LiveObject> callback) {

		for(Iterator<? extends Layer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().ellipsesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.nonVisualLayers() ; layers.hasNext() ; ) layers.next().ellipsesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().rectanglesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.nonVisualLayers() ; layers.hasNext() ; ) layers.next().rectanglesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().linearLinesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.nonVisualLayers() ; layers.hasNext() ; ) layers.next().linearLinesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().pointLinesIterator().forEachRemaining(callback);
		for(Iterator<? extends Layer> layers = artboard.nonVisualLayers() ; layers.hasNext() ; ) layers.next().pointLinesIterator().forEachRemaining(callback);

	}

	/**
	 * Write constructor for a CTSP3 file.
	 *
	 * @param project project to write
	 * @param saveAs name for the resulting file
	 */
	public CTSP3File(CSSSProject project , String saveAs) {

		super(project , saveAs , FILE_EXTENSION);

	}

	/**
	 * Read constructor for a CTSP3 file.
	 *
	 * @param fileName name of the file to load
	 */
	public CTSP3File(String fileName) {

		super(fileName , FILE_EXTENSION);

	}

	/*
	 * WRITE METHODS
	 */

	/**
	 * Builds the nonvisual data, then writes the file. The data is built first because it is checked against NVQ's rules as it is built,
	 * and opening the file for writing empties it: if the data can't be written, the file on disk is left as it was.
	 *
	 * @throws IOException if the nonvisual data can't be written as NVQ, or writing fails.
	 */
	@Override public void write() throws IOException {

		try {

			NVQBuilder builder = new NVQBuilder(project);
			nvqDocument = builder.writer().write();
			nvqEditorData = builder.editorData();

		} catch(NVQFormatException e) {

			throw new IOException("The nonvisual data can't be saved: " + e.getMessage() , e);

		}

		super.write();

	}

	@Override public void write(FileOutputStream writer) throws IOException {

		if(nvqDocument == null) {

			NVQBuilder builder = new NVQBuilder(project);
			nvqDocument = builder.writer().write();
			nvqEditorData = builder.editorData();

		}

		putString(FILE_NAME , writer);
		putInt(FILE_VERSION , writer);
		super.write(writer);
		writePaletteSet(writer);
		writeObjectCells(writer);
		putByteArray(nvqDocument , writer);
		putByteArray(nvqEditorData , writer);

		List<String> appended = new ArrayList<>();
		for(Iterator<Artboard> artboards = project.looseArtboards() ; artboards.hasNext() ; ) {

			Artboard next = artboards.next();
			if(project.isAppendedToTopRow(next)) appended.add(next.name);

		}

		putInt(appended.size() , writer);
		for(String x : appended) putString(x , writer);

		List<String> appendedAnimations = new ArrayList<>();
		project.forEachAnimation(animation -> {

			if(project.isAppendedToTopRow(animation)) appendedAnimations.add(animation.name());

		});

		putInt(appendedAnimations.size() , writer);
		for(String x : appendedAnimations) putString(x , writer);

		writeTileData(writer);

	}

	private void writeTileData(FileOutputStream writer) throws IOException {

		List<TileSet> sets = project.getTileSets();
		putInt(sets.size() , writer);
		for(TileSet set : sets) {

			putString(set.name() , writer);
			putInt(set.nextTileId() , writer);
			putInt(set.numberTiles() , writer);
			int selected = -1;
			for(int i = 0 ; i < set.numberTiles() ; i++) {

				EnvironmentTile tile = set.tile(i);
				putString(tile.name() , writer);
				putInt(tile.id() , writer);
				if(tile == set.selectedTile()) selected = i;

			}

			putInt(selected , writer);
			putInt(set.groups().size() , writer);
			for(TileGroup group : set.groups()) {

				putString(group.name() , writer);
				putInt(group.columns() , writer);
				putInt(group.rows() , writer);
				putInt(group.entries().size() , writer);
				for(TileGroup.Entry entry : group.entries()) {

					putInt(entry.tileId() , writer);
					putInt(entry.column() , writer);
					putInt(entry.row() , writer);

				}

			}

			putInt(set.terrains().size() , writer);
			for(Terrain terrain : set.terrains()) {

				putInt(terrain.id() , writer);
				putString(terrain.name() , writer);
				putInt(terrain.color() , writer);
				putInt(terrain.tileWidth() , writer);
				putInt(terrain.tileHeight() , writer);
				putInt(terrain.tiles().size() , writer);
				for(Terrain.TerrainTile tile : terrain.tiles()) {

					putInt(tile.tileId() , writer);
					putInt(tile.weight() , writer);
					putInt(tile.flags() , writer);
					for(int i = 0 ; i < 8 ; i++) putInt(tile.neighbor(i) , writer);

				}

			}

			putString(set.exportSetId() , writer);
			putString(set.exportFolder() , writer);
			putLong(set.exportRevision() , writer);
			putBoolean(set.exportIndexed() , writer);

		}

		List<TileLibrary.Entry> library = project.tileLibrary().entries();
		putInt(library.size() , writer);
		for(TileLibrary.Entry entry : library) {

			TileLibrary.Source source = entry.source();
			putString(source.sourcePath() , writer);
			putByteArray(source.ctst() , writer);
			putFiles(source.images() , writer);
			putFiles(source.palettes() , writer);
			putFiles(source.nvqs() , writer);

		}

		List<LevelChunk> levels = new ArrayList<>();
		project.forEachNonShallowCopiedArtboard(artboard -> {

			if(artboard.levelMap() != null) levels.add(new LevelChunk(artboard.name , artboard.levelMap().save()));

		});

		putInt(levels.size() , writer);
		for(LevelChunk chunk : levels) {

			putString(chunk.artboard() , writer);
			putLong(chunk.level().levelSeed() , writer);
			putByteArray(chunk.level().content() , writer);
			putInt(chunk.level().layerIds().length , writer);
			for(int i = 0 ; i < chunk.level().layerIds().length ; i++) {

				putInt(chunk.level().layerIds()[i] , writer);
				putString(chunk.level().visualLayers()[i] , writer);

			}

		}

	}

	//files that may be missing, each written as whether it is there, then its bytes
	private static void putFiles(byte[][] files , FileOutputStream writer) throws IOException {

		putInt(files.length , writer);
		for(byte[] file : files) {

			putBoolean(file != null , writer);
			if(file != null) putByteArray(file , writer);

		}

	}

	private static byte[][] getFiles(FileInputStream reader) throws IOException {

		byte[][] files = new byte[getInt(reader)][];
		for(int i = 0 ; i < files.length ; i++) if(getBoolean(reader)) files[i] = getByteArray(reader);
		return files;

	}

	private void writePaletteSet(FileOutputStream writer) throws IOException {

		PaletteSet set = project.paletteSet();
		putByteArray(set.primary().palette().occupiedCells().toByteArray() , writer);
		putString(set.primary().name() , writer);

		List<Subregion> regions = set.subregions();
		putInt(regions.size() , writer);
		for(Subregion x : regions) {

			putString(x.name() , writer);
			putInt(x.leftX() , writer);
			putInt(x.bottomY() , writer);
			putInt(x.width() , writer);
			putInt(x.height() , writer);

		}

		List<PaletteSet.Entry> entries = set.entries();
		putInt(entries.size() - 1 , writer);
		for(int i = 1 ; i < entries.size() ; i++) {

			ArtboardPalette palette = entries.get(i).palette();
			ByteBuffer texels = palette.texelData();
			byte[] cells = new byte[palette.usedCellCount() * palette.channelsPerPixel()];
			texels.get(0 , cells);

			putString(entries.get(i).name() , writer);
			putByteArray(cells , writer);
			putByteArray(palette.occupiedCells().toByteArray() , writer);

		}

		putInt(set.shownIndex() , writer);

	}

	private void writeObjectCells(FileOutputStream writer) throws IOException {

		int number = 0;
		for(Iterator<Artboard> artboards = project.nonShallowCopiedArtboards() ; artboards.hasNext() ; ) {

			if(numberObjectCells(artboards.next()) > 0) number++;

		}

		putInt(number , writer);
		for(Iterator<Artboard> artboards = project.nonShallowCopiedArtboards() ; artboards.hasNext() ; ) {

			Artboard artboard = artboards.next();
			int count = numberObjectCells(artboard);
			if(count == 0) continue;

			short[] cells = new short[count];
			int[] index = {0};
			forEachObjectInSaveOrder(artboard , object -> {

				if(object instanceof Line asLine) cells[index[0]++] = pack(asLine.cell());
				else if(object instanceof Shape asShape) {

					cells[index[0]++] = pack(asShape.borderCell());
					cells[index[0]++] = pack(asShape.fillCell());

				}

			});

			putString(artboard.name , writer);
			putShortArray(cells , writer);

		}

	}

	//the number of cell values the objects of an artboard need, one per line and two per shape
	private static int numberObjectCells(Artboard artboard) {

		int[] count = {0};
		forEachObjectInSaveOrder(artboard , object -> count[0] += object instanceof Shape ? 2 : 1);
		return count[0];

	}

	private static short pack(LookupPixel cell) {

		return cell == null ? NO_CELL : (short) (cell.unsignedLookupY() * 256 + cell.unsignedLookupX());

	}

	/*
	 * READ METHODS
	 */

	@Override public void read(FileInputStream reader) throws IOException {

		String fileName = getString(reader);
		if(!fileName.equals(FILE_NAME)) throw new IOException("File format invalid.");

		fileVersion = getInt(reader);
		if(fileVersion < SWAP_BY_UPDATES_FILE_VERSION || fileVersion > FILE_VERSION) throw new IOException("File format invalid.");

		super.read(reader);

		primaryOccupied = getByteArray(reader);
		primaryName = getString(reader);

		subregions = new SubregionChunk[getInt(reader)];
		for(int i = 0 ; i < subregions.length ; i++) {

			subregions[i] = new SubregionChunk(getString(reader) , getInt(reader) , getInt(reader) , getInt(reader) , getInt(reader));

		}

		variants = new VariantChunk[getInt(reader)];
		for(int i = 0 ; i < variants.length ; i++) variants[i] = new VariantChunk(getString(reader) , getByteArray(reader) , getByteArray(reader));

		shownIndex = getInt(reader);

		objectCells = new ObjectCellsChunk[getInt(reader)];
		for(int i = 0 ; i < objectCells.length ; i++) objectCells[i] = new ObjectCellsChunk(getString(reader) , getShortArray(reader));

		if(fileVersion >= NVQ_FILE_VERSION) {

			nvqDocument = getByteArray(reader);
			nvqEditorData = getByteArray(reader);

		}

		if(fileVersion >= APPENDED_ARTBOARDS_FILE_VERSION) {

			appendedToTopRow = new String[getInt(reader)];
			for(int i = 0 ; i < appendedToTopRow.length ; i++) appendedToTopRow[i] = getString(reader);

		}

		if(fileVersion >= APPENDED_ANIMATIONS_FILE_VERSION) {

			appendedAnimationsToTopRow = new String[getInt(reader)];
			for(int i = 0 ; i < appendedAnimationsToTopRow.length ; i++) appendedAnimationsToTopRow[i] = getString(reader);

		}

		if(fileVersion >= LEVELS_FILE_VERSION) readTileData(reader);
		else if(fileVersion >= TILE_SETS_FILE_VERSION) {

			tileSets = new TileSetChunk[getInt(reader)];
			for(int i = 0 ; i < tileSets.length ; i++) {

				String name = getString(reader);
				//the base size, which the size rule replaced
				getInt(reader);
				getInt(reader);
				String[] tiles = new String[getInt(reader)];
				for(int j = 0 ; j < tiles.length ; j++) tiles[j] = getString(reader);
				tileSets[i] = new TileSetChunk(name , tiles , new int[tiles.length] , 1 , 0 , List.of() , List.of() , "" , "" , 0 , false);

			}

			tilePlacements = new TilePlacementChunk[getInt(reader)];
			for(int i = 0 ; i < tilePlacements.length ; i++) {

				tilePlacements[i] = new TilePlacementChunk(getString(reader) , getString(reader) , getString(reader) , getInt(reader) , getInt(reader));

			}

		}

	}

	private void readTileData(FileInputStream reader) throws IOException {

		tileSets = new TileSetChunk[getInt(reader)];
		for(int i = 0 ; i < tileSets.length ; i++) {

			String name = getString(reader);
			int nextTileId = getInt(reader);
			String[] tiles = new String[getInt(reader)];
			int[] tileIds = new int[tiles.length];
			for(int j = 0 ; j < tiles.length ; j++) {

				tiles[j] = getString(reader);
				tileIds[j] = getInt(reader);

			}

			int selected = getInt(reader);
			List<TileGroup> groups = new ArrayList<>();
			for(int j = getInt(reader) ; j > 0 ; j--) {

				String groupName = getString(reader);
				int columns = getInt(reader) , rows = getInt(reader);
				List<TileGroup.Entry> entries = new ArrayList<>();
				for(int k = getInt(reader) ; k > 0 ; k--) entries.add(new TileGroup.Entry(getInt(reader) , getInt(reader) , getInt(reader)));
				groups.add(new TileGroup(groupName , columns , rows , entries));

			}

			List<Terrain> terrains = new ArrayList<>();
			for(int j = getInt(reader) ; j > 0 ; j--) {

				int id = getInt(reader);
				String terrainName = getString(reader);
				int color = getInt(reader) , tileWidth = getInt(reader) , tileHeight = getInt(reader);
				List<Terrain.TerrainTile> terrainTiles = new ArrayList<>();
				for(int k = getInt(reader) ; k > 0 ; k--) {

					int tileId = getInt(reader) , weight = getInt(reader) , flags = getInt(reader);
					int[] neighbors = new int[8];
					for(int n = 0 ; n < 8 ; n++) neighbors[n] = getInt(reader);
					terrainTiles.add(new Terrain.TerrainTile(tileId , weight , flags , neighbors));

				}

				terrains.add(new Terrain(id , terrainName , color , tileWidth , tileHeight , terrainTiles));

			}

			String exportSetId = getString(reader) , exportFolder = getString(reader);
			long exportRevision = getLong(reader);
			boolean exportIndexed = getBoolean(reader);
			tileSets[i] = new TileSetChunk(
				name ,
				tiles ,
				tileIds ,
				nextTileId ,
				selected ,
				groups ,
				terrains ,
				exportSetId ,
				exportFolder ,
				exportRevision ,
				exportIndexed
			);

		}

		tileLibrary = new TileLibrary.Source[getInt(reader)];
		for(int i = 0 ; i < tileLibrary.length ; i++) {

			String sourcePath = getString(reader);
			byte[] ctst = getByteArray(reader);
			byte[][] images = getFiles(reader) , palettes = getFiles(reader) , nvqs = getFiles(reader);
			tileLibrary[i] = new TileLibrary.Source(sourcePath , ctst , images , palettes , nvqs);

		}

		levels = new LevelChunk[getInt(reader)];
		for(int i = 0 ; i < levels.length ; i++) {

			String artboard = getString(reader);
			long levelSeed = getLong(reader);
			byte[] content = getByteArray(reader);
			int[] layerIds = new int[getInt(reader)];
			String[] visualLayers = new String[layerIds.length];
			for(int j = 0 ; j < layerIds.length ; j++) {

				layerIds[j] = getInt(reader);
				visualLayers[j] = getString(reader);

			}

			levels[i] = new LevelChunk(artboard , new LevelMap.Saved(levelSeed , content , layerIds , visualLayers));

		}

	}

	/**
	 * Returns the files of the loaded tile sets, empty for files older than {@link #LEVELS_FILE_VERSION}.
	 *
	 * @return What each loaded set was loaded from, in the library's order.
	 */
	public TileLibrary.Source[] tileLibrary() {

		verifyReadValid();
		return tileLibrary;

	}

	/**
	 * Returns the artboards' levels, empty for files older than {@link #LEVELS_FILE_VERSION}.
	 *
	 * @return The saved levels.
	 */
	public LevelChunk[] levels() {

		verifyReadValid();
		return levels;

	}

	/**
	 * Returns the tile sets of the file, empty for files older than {@link #TILE_SETS_FILE_VERSION}.
	 *
	 * @return The saved tile sets.
	 */
	public TileSetChunk[] tileSets() {

		verifyReadValid();
		return tileSets;

	}

	/**
	 * Returns the placed tiles of the file, empty for files older than {@link #TILE_SETS_FILE_VERSION}.
	 *
	 * @return The saved placed tiles.
	 */
	public TilePlacementChunk[] tilePlacements() {

		verifyReadValid();
		return tilePlacements;

	}

	/**
	 * Returns the names of the loose artboards that follow the top row, empty for files older than {@link #APPENDED_ARTBOARDS_FILE_VERSION}.
	 *
	 * @return Names of the artboards appended to the top row.
	 */
	public String[] appendedToTopRow() {

		verifyReadValid();
		return appendedToTopRow;

	}

	/**
	 * Returns the names of the animations that follow the top row, empty for files older than {@link #APPENDED_ANIMATIONS_FILE_VERSION}.
	 *
	 * @return Names of the animations appended to the top row.
	 */
	public String[] appendedAnimationsToTopRow() {

		verifyReadValid();
		return appendedAnimationsToTopRow;

	}

	/**
	 * Returns the occupied cells of the primary palette as {@link java.util.BitSet#toByteArray()} gives them. A call to {@link #read()}
	 * must precede this method, as for the other getters.
	 *
	 * @return Occupied cells of the primary palette.
	 */
	public byte[] primaryOccupied() {

		verifyReadValid();
		return primaryOccupied;

	}

	@Override public boolean zeroTimeFramesAreOff() {

		return fileVersion >= FRAMES_OFF_AT_ZERO_FILE_VERSION;

	}

	/**
	 * Returns the name of the primary palette.
	 *
	 * @return Name of the primary palette.
	 */
	public String primaryName() {

		verifyReadValid();
		return primaryName;

	}

	/**
	 * Returns the subregions.
	 *
	 * @return The subregions.
	 */
	public SubregionChunk[] subregions() {

		verifyReadValid();
		return subregions;

	}

	/**
	 * Returns the palettes other than the primary.
	 *
	 * @return The variant palettes.
	 */
	public VariantChunk[] variants() {

		verifyReadValid();
		return variants;

	}

	/**
	 * Returns the index of the palette that was shown.
	 *
	 * @return Index of the shown palette.
	 */
	public int shownIndex() {

		verifyReadValid();
		return shownIndex;

	}

	/**
	 * Returns the palette cells shapes and lines draw with, per artboard.
	 *
	 * @return Object cell chunks.
	 */
	public ObjectCellsChunk[] objectCells() {

		verifyReadValid();
		return objectCells;

	}

	/**
	 * Returns the NVQ document holding the project's nonvisual data, or {@code null} for files older than {@link #NVQ_FILE_VERSION}.
	 *
	 * @return The NVQ document's bytes, or {@code null}.
	 */
	public byte[] nvqDocument() {

		verifyReadValid();
		return nvqDocument;

	}

	/**
	 * Returns the editor's data about the nonvisual data, or {@code null} for files older than {@link #NVQ_FILE_VERSION}.
	 *
	 * @return The editor's data, or {@code null}.
	 */
	public byte[] nvqEditorData() {

		verifyReadValid();
		return nvqEditorData;

	}

}
