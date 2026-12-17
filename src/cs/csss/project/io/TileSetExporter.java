package cs.csss.project.io;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.TileLibrary;
import cs.csss.project.TilePixels;
import cs.csss.project.TileSet;
import cs.csss.project.nvq.NVQBuilder;
import cs.csss.ui.menus.ExportTileSetMenu;
import net.ss.tiles.CtstWriter;
import net.ss.tiles.Terrain;
import net.ss.tiles.TileGroup;

/**
 * Exports an authored tile set as a STEEL's Tiles set: a {@code .ctst} file, its atlas image, and an {@code .nvq} document when its tiles
 * have nonvisual data or tags.
 *
 * <p>
 * 	<b>Atlas:</b> the picker groups are laid out first, each as its grid of cells, then the tiles in no group, in rows. A tile in several
 * 	groups is drawn once, where its first group puts it. The art is each tile artboard's visible visual layers.
 * </p>
 * <p>
 * 	<b>Indexed art</b> is two images: the atlas, whose red and green are a column and row of the palette image and whose alpha is 0 where
 * 	there's no pixel, and {@code <name>.palette.png}, holding each color used once. This is the convention {@link TileLibrary#readFromDisk}
 * 	reads.
 * </p>
 * <p>
 * 	<b>NVQ:</b> the document is the project's nonvisual data, as an export with NVQ data writes it, named {@code <namespace>/<file name>}.
 * 	Each tile links to the frame of its artboard.
 * </p>
 * <p>
 * 	Use: construct, run {@link #gather} on the render thread, then {@link #write} on any thread.
 * </p>
 */
public final class TileSetExporter {

	private final CSSSProject project;
	private final TileSet set;
	private final ExportTileSetMenu.Choices choices;

	//filled by gather
	private int atlasWidth , atlasHeight;
	private byte[] atlas;
	private final Map<Integer , int[]> places = new LinkedHashMap<>();
	private final List<EnvironmentTile> tiles = new ArrayList<>();
	private boolean hasNonvisualData;

	/**
	 * Creates an exporter.
	 *
	 * @param project the project
	 * @param set a set with at least one tile
	 * @param choices what the export dialogue was given
	 */
	public TileSetExporter(CSSSProject project , TileSet set , ExportTileSetMenu.Choices choices) {

		this.project = project;
		this.set = set;
		this.choices = choices;

	}

	/**
	 * Lays out the atlas and copies the tiles' art into it.
	 */
	@RenderThreadOnly public void gather() {

		for(int i = 0 ; i < set.numberTiles() ; i++) tiles.add(set.tile(i));
		layOut();

		atlas = new byte[atlasWidth * atlasHeight * 4];
		ArtboardPalette palette = project.visualPalette();
		for(EnvironmentTile tile : tiles) {

			int[] place = places.get(tile.id());
			Artboard board = tile.board();
			TilePixels art = new TilePixels.OfArtboard(board);
			int width = board.width() , height = board.height();
			for(int row = 0 ; row < height ; row++) for(int column = 0 ; column < width ; column++) {

				LookupPixel lookup = art.lookupOrNull(column , height - 1 - row);
				if(lookup == null) continue;
				ColorPixel color = palette.get(lookup);
				if(color.a() == 0) continue;
				int at = ((place[1] + row) * atlasWidth + place[0] + column) * 4;
				atlas[at] = color.r();
				atlas[at + 1] = color.g();
				atlas[at + 2] = color.b();
				atlas[at + 3] = color.a();

			}

			hasNonvisualData |= hasNonvisualData(board);

		}

	}

	private static boolean hasNonvisualData(Artboard board) {

		if(!board.frameData().tags().isEmpty()) return true;
		for(java.util.Iterator<NonVisualLayer> layers = board.nonVisualLayers() ; layers.hasNext() ; ) if(layers.next().mods() > 0) return true;
		return false;

	}

	/*
	 * Shelf packing in whole cells: blocks go left to right, starting a new shelf when the next doesn't fit the atlas's width, which is about
	 * the square root of the total area, and at least the widest block.
	 */
	private void layOut() {

		int cellWidth = set.cellWidth() , cellHeight = set.cellHeight();
		Map<Integer , EnvironmentTile> byId = new HashMap<>();
		for(EnvironmentTile tile : tiles) byId.put(tile.id() , tile);

		//each block: width , height , then (tile ID , x , y) for each tile it places
		List<int[]> blocks = new ArrayList<>();
		java.util.Set<Integer> placed = new java.util.HashSet<>();
		for(TileGroup group : set.groups()) {

			List<Integer> entries = new ArrayList<>();
			int width = 0 , height = 0;
			for(TileGroup.Entry entry : group.entries()) {

				EnvironmentTile tile = byId.get(entry.tileId());
				if(tile == null || !placed.add(tile.id())) continue;
				int x = entry.column() * cellWidth , y = entry.row() * cellHeight;
				width = Math.max(width , x + tile.width());
				height = Math.max(height , y + tile.height());
				entries.add(tile.id());
				entries.add(x);
				entries.add(y);

			}

			if(!entries.isEmpty()) blocks.add(block(width , height , entries));

		}

		for(EnvironmentTile tile : tiles) if(placed.add(tile.id())) blocks.add(block(tile.width() , tile.height() , List.of(tile.id() , 0 , 0)));

		long area = 0;
		int widest = 0;
		for(int[] block : blocks) {

			area += (long)block[0] * block[1];
			widest = Math.max(widest , block[0]);

		}

		int target = Math.max(widest , (int)Math.ceil(Math.sqrt(area) / cellWidth) * cellWidth);
		int x = 0 , y = 0 , shelf = 0;
		atlasWidth = 0;
		for(int[] block : blocks) {

			if(x > 0 && x + block[0] > target) {

				x = 0;
				y += shelf;
				shelf = 0;

			}

			for(int i = 2 ; i < block.length ; i += 3) places.put(block[i] , new int[] {x + block[i + 1] , y + block[i + 2]});
			x += block[0];
			shelf = Math.max(shelf , block[1]);
			atlasWidth = Math.max(atlasWidth , x);

		}

		atlasHeight = y + shelf;

	}

	private static int[] block(int width , int height , List<Integer> entries) {

		int[] block = new int[2 + entries.size()];
		block[0] = width;
		block[1] = height;
		for(int i = 0 ; i < entries.size() ; i++) block[2 + i] = entries.get(i);
		return block;

	}

	/**
	 * Writes the files.
	 *
	 * @return the paths written, for telling the user
	 * @throws IOException if a file can't be written
	 * @throws Exception if the nonvisual data breaks an NVQ rule
	 */
	public List<String> write() throws Exception {

		Path folder = Path.of(choices.folder());
		String base = choices.fileName();
		List<String> written = new ArrayList<>();

		Path imagePath = folder.resolve(base + ".png");
		if(choices.indexed()) {

			Path palettePath = folder.resolve(base + ".palette.png");
			writeIndexed(imagePath , palettePath);
			written.add(palettePath.toString());

		} else writePng(imagePath , atlas , atlasWidth , atlasHeight);

		written.add(0 , imagePath.toString());

		String namespace = choices.setId().substring(0 , choices.setId().indexOf('/'));
		net.ss.tiles.TileSet.Builder builder = net.ss.tiles.TileSet.builder(choices.setId() , choices.displayName() , choices.revision());
		int image = builder.addImage(imagePath.getFileName().toString() , atlasWidth , atlasHeight , crc(Files.readAllBytes(imagePath)));
		for(EnvironmentTile tile : tiles) {

			int[] place = places.get(tile.id());
			builder.addTile(tile.id() , tile.name() , tile.width() , tile.height() , image , place[0] , place[1]);

		}

		for(TileGroup group : set.groups()) {

			List<TileGroup.Entry> entries = new ArrayList<>();
			for(TileGroup.Entry entry : group.entries()) if(places.containsKey(entry.tileId())) entries.add(entry);
			if(!entries.isEmpty()) builder.addGroup(group.name() , group.columns() , group.rows() , entries);

		}

		for(Terrain terrain : set.terrains()) if(!terrain.tiles().isEmpty()) builder.addTerrain(terrain);

		if(hasNonvisualData) {

			NVQBuilder nvq = new NVQBuilder(project);
			byte[] document = nvq.writer().write();
			Path nvqPath = folder.resolve(TileLibrary.nvqFileName(namespace + "/" + base));
			Files.write(nvqPath , document);
			written.add(nvqPath.toString());
			int index = builder.addNvqDocument(namespace + "/" + base , crc(document));
			for(EnvironmentTile tile : tiles) builder.linkNvq(tile.id() , index , tile.board().name);

		}

		builder.putMetadata("producer" , NVQBuilder.PRODUCER);
		Path ctstPath = folder.resolve(base + ".ctst");
		Files.write(ctstPath , CtstWriter.write(builder.build()));
		written.add(0 , ctstPath.toString());
		return written;

	}

	private void writeIndexed(Path imagePath , Path palettePath) throws IOException {

		//each color used gets a cell of the palette image, in the order first met, 256 to a row
		Map<Integer , Integer> cells = new LinkedHashMap<>();
		byte[] indices = new byte[atlas.length];
		for(int at = 0 ; at < atlas.length ; at += 4) {

			if(atlas[at + 3] == 0) continue;
			int color = (atlas[at] & 0xFF) << 24 | (atlas[at + 1] & 0xFF) << 16 | (atlas[at + 2] & 0xFF) << 8 | atlas[at + 3] & 0xFF;
			int cell = cells.computeIfAbsent(color , _ -> cells.size());
			if(cell >= 256 * 256) throw new IOException("The set uses more than 65536 colors, which indices can't address.");
			indices[at] = (byte)(cell % 256);
			indices[at + 1] = (byte)(cell / 256);
			indices[at + 3] = (byte)0xFF;

		}

		int paletteWidth = Math.max(1 , Math.min(256 , cells.size())) , paletteHeight = Math.max(1 , (cells.size() + 255) / 256);
		byte[] palette = new byte[paletteWidth * paletteHeight * 4];
		int cell = 0;
		for(int color : cells.keySet()) {

			int at = cell++ * 4;
			palette[at] = (byte)(color >>> 24);
			palette[at + 1] = (byte)(color >>> 16);
			palette[at + 2] = (byte)(color >>> 8);
			palette[at + 3] = (byte)color;

		}

		writePng(imagePath , indices , atlasWidth , atlasHeight);
		writePng(palettePath , palette , paletteWidth , paletteHeight);

	}

	/*
	 * Written with ImageIO rather than stb_image_write, which the program sets to flip rows globally for its bottom-up exports. Rows are top
	 * first, as CTST's tile rectangles count them.
	 */
	private static void writePng(Path path , byte[] rgba , int width , int height) throws IOException {

		BufferedImage image = new BufferedImage(width , height , BufferedImage.TYPE_INT_ARGB);
		int[] argb = new int[width * height];
		for(int i = 0 ; i < argb.length ; i++) {

			int at = i * 4;
			argb[i] = (rgba[at + 3] & 0xFF) << 24 | (rgba[at] & 0xFF) << 16 | (rgba[at + 1] & 0xFF) << 8 | rgba[at + 2] & 0xFF;

		}

		image.setRGB(0 , 0 , width , height , argb , 0 , width);
		if(!ImageIO.write(image , "png" , path.toFile())) throw new IOException(path + " couldn't be written.");

	}

	private static long crc(byte[] bytes) {

		CRC32 crc = new CRC32();
		crc.update(bytes);
		return crc.getValue();

	}

}
