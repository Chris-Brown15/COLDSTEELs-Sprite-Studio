package cs.csss.project;

import static org.lwjgl.opengl.GL11C.GL_NEAREST;
import static org.lwjgl.opengl.GL11C.GL_RGBA;
import static org.lwjgl.opengl.GL11C.GL_RGBA8;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11C.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11C.glBindTexture;
import static org.lwjgl.opengl.GL11C.glDeleteTextures;
import static org.lwjgl.opengl.GL11C.glGenTextures;
import static org.lwjgl.opengl.GL11C.glPixelStorei;
import static org.lwjgl.opengl.GL11C.glTexImage2D;
import static org.lwjgl.opengl.GL11C.glTexParameteri;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.lwjgl.system.MemoryUtil;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.LookupPixel;
import net.ss.tiles.CtstReader;
import net.ss.tiles.ImageRef;
import net.ss.tiles.JoinReport;
import net.ss.tiles.LoadedTileSet;
import net.ss.tiles.NvqDocumentView;
import net.ss.tiles.Tile;
import net.ss.tiles.TileSet;
import net.ss.tiles.TileSets;
import net.steelsoftworks.nvq.Document;
import sc.core.SCShutDown;

/**
 * The tile sets a project has loaded from {@code .ctst} files, with no artboards made for them (CTST spec, STEEL's Tiles). Level maps
 * (see {@link LevelMap}) place their tiles.
 *
 * <p>
 * 	<b>Sprite Studio's conventions for the names a {@code .ctst} file uses</b>, which the format leaves to programs:
 * </p>
 * <ul>
 * 	<li>An image name is a path relative to the {@code .ctst} file.</li>
 * 	<li>If a file named like the image with {@code .palette.png} in place of {@code .png} is beside it, the image is indexed: each pixel's red
 * 		and green are a column and row of that palette image, and alpha 0 is empty. Otherwise it is a color image.</li>
 * 	<li>An NVQ document name {@code ns/name} is the file {@code name.nvq} beside the {@code .ctst} file.</li>
 * </ul>
 * <p>
 * 	Everything a set was loaded from is kept in the project, so a project opens on any machine. Each image's colors are added to the
 * 	project's primary palette once, when the set loads, and the tiles' pixels become lookups into it.
 * </p>
 */
public final class TileLibrary implements SCShutDown {

	/**
	 * The files a tile set was loaded from.
	 *
	 * @param sourcePath where the {@code .ctst} file was, or empty
	 * @param ctst the {@code .ctst} file
	 * @param images each image's file, by the set's image index, or {@code null} where it wasn't found
	 * @param palettes each indexed image's palette file, or {@code null} for a color image
	 * @param nvqs each NVQ document's file, by the set's document index, or {@code null} where it wasn't found
	 */
	public record Source(String sourcePath , byte[] ctst , byte[][] images , byte[][] palettes , byte[][] nvqs) {}

	/**
	 * A loaded image: its size, and its pixels as lookups into the project's primary palette, top row first.
	 */
	public static final class Image {

		final int width , height;
		final LookupPixel[] lookups;
		int texture;

		Image(int width , int height , LookupPixel[] lookups) {

			this.width = width;
			this.height = height;
			this.lookups = lookups;

		}

		/** @return the OpenGL texture the panel draws thumbnails with, or 0 */
		public int texture() {

			return texture;

		}

	}

	/**
	 * A loaded tile set with what it was loaded from.
	 */
	public static final class Entry {

		private final LoadedTileSet loaded;
		private final Source source;
		private final Image[] images;
		private final List<String> problems;

		Entry(LoadedTileSet loaded , Source source , Image[] images , List<String> problems) {

			this.loaded = loaded;
			this.source = source;
			this.images = images;
			this.problems = List.copyOf(problems);

		}

		/** @return the loaded set */
		public LoadedTileSet loaded() {

			return loaded;

		}

		/** @return what it was loaded from */
		public Source source() {

			return source;

		}

		/** @return what loading found wrong: missing files, sizes that don't match, NVQ frames that don't fit */
		public List<String> problems() {

			return problems;

		}

		/**
		 * @param index an image index of the set
		 * @return the loaded image, or {@code null}
		 */
		public Image image(int index) {

			return images[index];

		}

		/**
		 * Returns the art of a tile, for drawing it into an artboard.
		 *
		 * @param tileId a tile of the set
		 * @return the tile's pixels, or {@code null} if its image isn't loaded
		 */
		public TilePixels pixels(int tileId) {

			Tile tile = loaded.set().tile(tileId);
			if(tile == null || !loaded.isDrawable(tileId) || images[tile.image()] == null) return null;
			Image image = images[tile.image()];
			return new TilePixels() {

				@Override public int width() {

					return tile.width();

				}

				@Override public int height() {

					return tile.height();

				}

				@Override public LookupPixel lookupOrNull(int x , int y) {

					//tiles count rows from the top of their image, placements from the bottom of the tile
					return image.lookups[(tile.top() + tile.height() - 1 - y) * image.width + tile.left() + x];

				}

			};

		}

	}

	private final TileSets sets = new TileSets();
	private final List<Entry> entries = new ArrayList<>();
	private boolean freed = false;

	/** @return the loaded sets, which level maps attach */
	public TileSets sets() {

		return sets;

	}

	/** @return the loaded sets with their sources, in the order they were loaded */
	public List<Entry> entries() {

		return Collections.unmodifiableList(entries);

	}

	/**
	 * @param set a loaded set
	 * @return its entry, or {@code null}
	 */
	public Entry entry(LoadedTileSet set) {

		for(Entry x : entries) if(x.loaded == set) return x;
		return null;

	}

	/**
	 * @param setId a set ID
	 * @return the entry of the loaded set with that ID, or {@code null}
	 */
	public Entry entry(String setId) {

		LoadedTileSet set = sets.get(setId);
		return set == null ? null : entry(set);

	}

	/**
	 * Reads a {@code .ctst} file and the files it names from disk, by Sprite Studio's conventions. Files that are missing are left
	 * {@code null}; loading then reports them.
	 *
	 * @param ctstPath the {@code .ctst} file
	 * @return what to load
	 * @throws IOException if the {@code .ctst} file can't be read
	 * @throws net.ss.tiles.CtstFormatException if it isn't a valid tile set
	 */
	public static Source readFromDisk(Path ctstPath) throws IOException {

		byte[] ctst = Files.readAllBytes(ctstPath);
		TileSet set = CtstReader.read(ctst);
		Path folder = ctstPath.toAbsolutePath().getParent();
		byte[][] images = new byte[set.images().size()][] , palettes = new byte[set.images().size()][];
		for(int i = 0 ; i < images.length ; i++) {

			String name = set.images().get(i).name();
			images[i] = readIfThere(folder.resolve(name));
			if(name.endsWith(".png")) palettes[i] = readIfThere(folder.resolve(name.substring(0 , name.length() - 4) + ".palette.png"));

		}

		byte[][] nvqs = new byte[set.nvqDocuments().size()][];
		for(int i = 0 ; i < nvqs.length ; i++) nvqs[i] = readIfThere(folder.resolve(nvqFileName(set.nvqDocuments().get(i).name())));
		return new Source(ctstPath.toAbsolutePath().toString() , ctst , images , palettes , nvqs);

	}

	/**
	 * Returns the file name Sprite Studio gives an NVQ document name: the part after the last {@code /}, with {@code .nvq}.
	 *
	 * @param documentName an NVQ document name
	 * @return the file name
	 */
	public static String nvqFileName(String documentName) {

		return documentName.substring(documentName.lastIndexOf('/') + 1) + ".nvq";

	}

	private static byte[] readIfThere(Path path) {

		try {

			return Files.isRegularFile(path) ? Files.readAllBytes(path) : null;

		} catch(IOException e) {

			return null;

		}

	}

	/**
	 * Loads a tile set: joins it to its images and NVQ documents, adds its images' colors to the project's primary palette, and makes the
	 * panel's textures. What doesn't join is reported in the entry's {@link Entry#problems()}.
	 *
	 * @param project the project whose palette the tiles use
	 * @param source what to load
	 * @return the entry
	 * @throws IllegalStateException if a set with the same set ID is loaded
	 */
	@RenderThreadOnly public Entry load(CSSSProject project , Source source) {

		TileSet set = CtstReader.read(source.ctst());
		LoadedTileSet loaded = sets.load(set , false);
		List<String> problems = new ArrayList<>();
		Image[] images = new Image[set.images().size()];
		for(int i = 0 ; i < images.length ; i++) {

			ImageRef reference = set.images().get(i);
			if(source.images()[i] == null) {

				problems.add("Image " + reference.name() + " wasn't found.");
				continue;

			}

			images[i] = decode(project , source.images()[i] , source.palettes()[i]);
			if(images[i] == null) {

				problems.add("Image " + reference.name() + " couldn't be read.");
				continue;

			}

			JoinReport report = loaded.attachImage(i , images[i].width , images[i].height , crcOf(source.images()[i]) , images[i]);
			problems.addAll(report.problems());
			problems.addAll(report.warnings());
			if(report.problems().isEmpty()) images[i].texture = texture(images[i] , project);

		}

		for(int i = 0 ; i < set.nvqDocuments().size() ; i++) {

			String name = set.nvqDocuments().get(i).name();
			if(source.nvqs()[i] == null) {

				problems.add("NVQ document " + name + " wasn't found as " + nvqFileName(name) + ".");
				continue;

			}

			try {

				Document document = Document.load(source.nvqs()[i]);
				JoinReport report = loaded.attachNvq(i , view(document) , crcOf(source.nvqs()[i]));
				problems.addAll(report.problems());
				problems.addAll(report.warnings());

			} catch(RuntimeException e) {

				problems.add("NVQ document " + name + " couldn't be read: " + e.getMessage());

			}

		}

		Entry entry = new Entry(loaded , source , images , problems);
		entries.add(entry);
		return entry;

	}

	/**
	 * Unloads a tile set no map uses, freeing its textures.
	 *
	 * @param entry a loaded set's entry
	 */
	@RenderThreadOnly public void unload(Entry entry) {

		sets.unload(entry.loaded);
		entries.remove(entry);
		freeTextures(entry);

	}

	/**
	 * Puts back a set {@link #unload} took out, for undo. Its images keep their lookups; their textures are made again.
	 *
	 * @param project the project
	 * @param entry the entry
	 * @param index where it was in the list
	 */
	@RenderThreadOnly public Entry restore(CSSSProject project , Entry entry , int index) {

		Entry again = load(project , entry.source);
		entries.remove(again);
		entries.add(Math.min(index , entries.size()) , again);
		return again;

	}

	private static void freeTextures(Entry entry) {

		for(Image image : entry.images) if(image != null && image.texture != 0) {

			glDeleteTextures(image.texture);
			image.texture = 0;

		}

	}

	private static long crcOf(byte[] bytes) {

		CRC32 crc = new CRC32();
		crc.update(bytes);
		return crc.getValue();

	}

	/**
	 * Decodes an image to lookups into the project's primary palette, applying its palette image if it is indexed.
	 *
	 * @return the image, or {@code null} if it can't be decoded
	 */
	@RenderThreadOnly private static Image decode(CSSSProject project , byte[] file , byte[] paletteFile) {

		int[] size = new int[2];
		byte[] rgba = rgba(file , size);
		if(rgba == null) return null;
		int width = size[0] , height = size[1];
		byte[] palette = null;
		int paletteWidth = 0;
		if(paletteFile != null) {

			int[] paletteSize = new int[2];
			palette = rgba(paletteFile , paletteSize);
			paletteWidth = paletteSize[0];
			if(palette == null) return null;

		}

		ArtboardPalette target = project.visualPalette();
		LookupPixel[] lookups = new LookupPixel[width * height];
		for(int i = 0 ; i < lookups.length ; i++) {

			int at = i * 4;
			if(rgba[at + 3] == 0) continue;
			byte r = rgba[at] , g = rgba[at + 1] , b = rgba[at + 2] , a = rgba[at + 3];
			if(palette != null) {

				int cell = ((g & 0xFF) * paletteWidth + (r & 0xFF)) * 4;
				if(cell + 3 >= palette.length || palette[cell + 3] == 0) continue;
				r = palette[cell];
				g = palette[cell + 1];
				b = palette[cell + 2];
				a = palette[cell + 3];

			}

			lookups[i] = target.putOrGetColors(new ChannelBuffer(r , g , b , a));

		}

		return new Image(width , height , lookups);

	}

	/*
	 * Decoded with ImageIO rather than stb_image, whose flip on load is a global setting other parts of the program change (BMP turns it on
	 * when its class loads). Rows come top first.
	 */
	private static byte[] rgba(byte[] file , int[] size) {

		try {

			BufferedImage image = ImageIO.read(new ByteArrayInputStream(file));
			if(image == null) return null;
			size[0] = image.getWidth();
			size[1] = image.getHeight();
			int[] argb = image.getRGB(0 , 0 , size[0] , size[1] , null , 0 , size[0]);
			byte[] bytes = new byte[argb.length * 4];
			for(int i = 0 ; i < argb.length ; i++) {

				bytes[i * 4] = (byte)(argb[i] >>> 16);
				bytes[i * 4 + 1] = (byte)(argb[i] >>> 8);
				bytes[i * 4 + 2] = (byte)argb[i];
				bytes[i * 4 + 3] = (byte)(argb[i] >>> 24);

			}

			return bytes;

		} catch(IOException e) {

			return null;

		}

	}

	/**
	 * Makes an RGBA texture of an image as the project's palette shows it, for the panel's thumbnails.
	 */
	@RenderThreadOnly private static int texture(Image image , CSSSProject project) {

		ArtboardPalette palette = project.visualPalette();
		ByteBuffer pixels = MemoryUtil.memCalloc(image.width * image.height * 4);
		try {

			for(int i = 0 ; i < image.lookups.length ; i++) {

				LookupPixel lookup = image.lookups[i];
				if(lookup == null) continue;
				var color = palette.get(lookup);
				pixels.put(i * 4 , color.r());
				pixels.put(i * 4 + 1 , color.g());
				pixels.put(i * 4 + 2 , color.b());
				pixels.put(i * 4 + 3 , project.channelsPerPixel() == 2 || project.channelsPerPixel() == 4 ? color.a() : (byte)0xFF);

			}

			int texture = glGenTextures();
			glBindTexture(GL_TEXTURE_2D , texture);
			glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MIN_FILTER , GL_NEAREST);
			glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MAG_FILTER , GL_NEAREST);
			glPixelStorei(GL_UNPACK_ALIGNMENT , 1);
			glTexImage2D(GL_TEXTURE_2D , 0 , GL_RGBA8 , image.width , image.height , 0 , GL_RGBA , GL_UNSIGNED_BYTE , pixels);
			glBindTexture(GL_TEXTURE_2D , 0);
			return texture;

		} finally {

			MemoryUtil.memFree(pixels);

		}

	}

	/**
	 * Wraps a loaded NVQ document for joining.
	 */
	static NvqDocumentView view(Document document) {

		return new NvqDocumentView() {

			@Override public int frameIndex(String name) {

				try {

					return document.frameIndex(name);

				} catch(NoSuchElementException e) {

					return MISSING;

				} catch(IllegalStateException e) {

					return AMBIGUOUS;

				}

			}

			@Override public int frameWidth(int frame) {

				return document.frame(frame).width();

			}

			@Override public int frameHeight(int frame) {

				return document.frame(frame).height();

			}

		};

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(freed) return;
		freed = true;
		for(Entry entry : entries) freeTextures(entry);
		entries.clear();

	}

	@Override public boolean isFreed() {

		return freed;

	}

}
