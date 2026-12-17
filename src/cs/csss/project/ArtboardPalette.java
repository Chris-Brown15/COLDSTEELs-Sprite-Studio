package cs.csss.project;

import static cs.csss.engine.Logging.*;
import static org.lwjgl.opengl.GL11C.GL_RED;
import static org.lwjgl.opengl.GL11C.GL_RGB;
import static org.lwjgl.opengl.GL11C.GL_RGBA;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL30C.GL_RG;
import static org.lwjgl.opengl.GL30C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL30C.GL_BLEND;
import static org.lwjgl.opengl.GL30C.glTexSubImage2D;
import static org.lwjgl.opengl.GL30C.glTexImage2D;
import static org.lwjgl.opengl.GL30C.glDisable;
import static org.lwjgl.opengl.GL30C.glEnable;
import static org.lwjgl.opengl.GL11C.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11C.GL_UNPACK_ROW_LENGTH;
import static org.lwjgl.opengl.GL11C.glPixelStorei;
import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.opengl.GL11C.nglTexSubImage2D;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memCopy;

import static sc.core.graphics.SCRendererConstants.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.EmptyStackException;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryStack;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.CSSSCamera;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.Pixel;
import cs.csss.engine.TransformPosition;
import cs.csss.misc.files.CSFolder;
import cs.csss.misc.utils.FlexableGraphic;
import sc.core.graphics.SCTexture;
import sc.core.graphics.SCVAO;
import sc.core.graphics.utils.SCVertexBufferBuilder;

/**
 * Texture used as a container of color values. The indices of pixels in the artboard are the values pixels of
 * {@link cs.csss.project.IndexTexture IndexTexture} will contain, which are used in shaders to lookup and display the correct color.
 *
 * <p>
 * 	Each position of the palette is a cell. A cell is occupied once it holds a color. New colors are appended to the lowest free cell
 * 	{@link #layout() the layout} allows, and the cells appended are remembered in order so undo can take the newest back off. Cells can
 * 	also be written anywhere directly, which is how the palette editor works, so the occupied cells need not be contiguous.
 * </p>
 */
@RenderThreadOnly public class ArtboardPalette extends SCTexture {

	/**
	 * OpenGL constant for the channel type for GL functions.
	 */
	public static final int glChannelType = GL_UNSIGNED_BYTE;

	public static final int MAX_WIDTH = 256 , MAX_HEIGHT = 256;

	/**
	 * Decides which cells of a palette new colors may be appended to and which can be found by color, and hears about appends. The
	 * default allows any free cell and finds every occupied one.
	 */
	public interface CellLayout {

		/**
		 * The layout of palettes that don't share their cells with anything.
		 */
		CellLayout DEFAULT = new CellLayout() {};

		/**
		 * Returns whether a new color may be appended to {@code slot} of {@code palette}.
		 *
		 * @param palette a palette
		 * @param slot row-major cell index
		 * @return Whether {@code slot} is free for appending.
		 */
		default boolean freeForAppend(ArtboardPalette palette , int slot) {

			return !palette.occupied.get(slot);

		}

		/**
		 * Returns whether the occupied cell {@code slot} of {@code palette} may be returned when searching for a color.
		 *
		 * @param palette a palette
		 * @param slot row-major cell index of an occupied cell
		 * @return Whether {@code slot} can be found by color.
		 */
		default boolean findable(ArtboardPalette palette , int slot) {

			return true;

		}

		/**
		 * Called after {@code color} was appended to {@code slot} of {@code palette}.
		 *
		 * @param palette a palette
		 * @param slot the cell appended to
		 * @param color the color appended
		 */
		default void appended(ArtboardPalette palette , int slot , ColorPixel color) {}

		/**
		 * Called after the color appended to {@code slot} of {@code palette} was popped.
		 *
		 * @param palette a palette
		 * @param slot the cell freed
		 */
		default void popped(ArtboardPalette palette , int slot) {}

	}

	//which cells hold a color, the cells appended in order, and the lowest cell that might be free for appending
	private final BitSet occupied = new BitSet();
	private int[] appendLog = new int[256];
	private int appendCount = 0 , searchHint = 0;
	private CellLayout layout = CellLayout.DEFAULT;
	//the set this palette belongs to, if it is one of a project's visual palettes
	PaletteSet set;
	//if this is a nonvisual layer type's data palette, the palette holding the colors its values are drawn with
	ArtboardPalette displayPalette;

	final int channelsPerPixel;
	
	private int	glDataFormat , pixelSizeBytes , paletteWidth = MAX_WIDTH , paletteHeight = MAX_HEIGHT;
	
	private volatile ByteBuffer paletteMemory;

	private boolean warnedFull = false;

	/**
	 * Maps a packed color (see {@link #packColor(ColorPixel)}) to the lowest used slot holding it, so color searches don't scan the whole
	 * palette. Only occupied cells the layout lets be found are indexed, excluding the two checkered background slots.
	 */
	private final HashMap<Integer , Integer> colorSlots = new HashMap<>();

	/**
	 * For these arrays, if there is an alpha channel available, it will contain either -1 or 0 depending upon if the background is 
	 * visible. In the case there is no alpha value, the background will always be visible
	 */
	final byte[] darkerCheckeredBackground , lighterCheckeredBackground;
	
	private SCVAO vao;
	private TransformPosition transform;
	
	/**
	 * Creates an artboard palette.
	 * 
	 * @param channelsPerPixel number of channels per pixel of this palette
	 */
	public ArtboardPalette(int channelsPerPixel) {
		
		this(channelsPerPixel , MAX_WIDTH , MAX_HEIGHT);

	}
	
	/**
	 * Creates an artboard palette.
	 * 
	 * @param channelsPerPixel number of channels per pixel for this palette
	 * @param width initial width of this palette
	 * @param height initial height of this palette
	 */
	public ArtboardPalette(int channelsPerPixel , int width , int height) {
		
		this.paletteWidth = width;
		this.paletteHeight = height;
		this.channelsPerPixel = channelsPerPixel;
		darkerCheckeredBackground = new byte[channelsPerPixel];
		lighterCheckeredBackground = new byte[channelsPerPixel];
		initializeCheckeredBackgroundColors();
		
	}
		
	/**
	 * Initializes this artboard palette.
	 */
	@RenderThreadOnly public void initialize() {

		FlexableGraphic graphic = new FlexableGraphic(paletteWidth , paletteHeight , 1 , channelsPerPixel , 0xff);
		
		initialize(graphic , IndexTexture.textureOptions);
		graphic.shutDown();
		
		pixelSizeBytes = channelsPerPixel;
		
		glDataFormat = switch(channelsPerPixel) {
			case 1 -> GL_RED;
			case 2 -> GL_RG;
			case 3 -> GL_RGB;
			case 4 -> GL_RGBA;
			default -> throw new IllegalArgumentException(channelsPerPixel + " is not a valid number of channels.");
		};
				
		paletteMemory = BufferUtils.createByteBuffer(paletteHeight * paletteWidth * channelsPerPixel);
		
		//the checkered background cells are written directly so they are never popped as appended colors
		put(0 , 0 , new PalettePixel(darkerCheckeredBackground));
		put(1 , 0 , new PalettePixel(lighterCheckeredBackground));
		searchHint = 2;

	 	SCVertexBufferBuilder vertices = new SCVertexBufferBuilder(POSITION_2D|UV);
	 	vertices.dimensions(paletteWidth, paletteHeight);
	 	vertices.midpoint(0 , 0);
	 	transform = new TransformPosition(vertices.attribute(POSITION_2D));
	 	vao = new SCVAO(vertices.attributes , STATIC_DRAW , vertices.get()); 	 		 		
	 	vao.drawAsElements(6, UINT);
	 		
	}
	
	void put(ColorPixel pixelData) {

		append(pixelData);

	}

	/**
	 * Appends {@code pixelData} to the lowest free cell, returning that cell, or -1 if no cell is free. Occupied cells are never
	 * overwritten, since pixels may still reference them.
	 */
	private int append(ColorPixel pixelData) {

		int slot = nextFreeSlot();
		if(slot == -1) {

			syserrln("This palette is full, the color was not added.");
			return -1;

		}

		put(slot % paletteWidth , slot / paletteWidth , pixelData);
		if(appendCount == appendLog.length) appendLog = Arrays.copyOf(appendLog , appendCount * 2);
		appendLog[appendCount++] = slot;
		searchHint = slot + 1;
		layout.appended(this , slot , pixelData);
		return slot;

	}

	/**
	 * Returns the lowest cell at or above the search hint that {@link #layout} allows appending to, or -1 if there is none. The hint only
	 * moves back when a cell is freed, so appending is amortized constant time.
	 */
	private int nextFreeSlot() {

		int cells = paletteWidth * paletteHeight;
		for(int slot = searchHint ; slot < cells ; slot++) if(layout.freeForAppend(this , slot)) {

			searchHint = slot;
			return slot;

		}

		searchHint = cells;
		return -1;

	}
	
	void setPaletteMemory(ByteBuffer texels , int width , int height) {
		
		activate();
		glTexSubImage2D(GL_TEXTURE_2D , 0 , 0 , 0 , width , height , glDataFormat , glChannelType , texels);
		deactivate();
		
	}
	
	void resizeAndCopy(int newWidth , int newHeight) {
		
		//information, not a problem
		sysoutln("Resizing, new palette is " + paletteWidth + " x " + paletteHeight);
		
		ByteBuffer newPaletteMemory = BufferUtils.createByteBuffer(paletteHeight * paletteWidth * channelsPerPixel);
		int palettePosition = paletteMemory.position();
		paletteMemory.position(0);
		memCopy(paletteMemory , newPaletteMemory);
		
		activate();			
		glTexImage2D(GL_TEXTURE_2D , 0 , glDataFormat , paletteWidth , paletteHeight , 0 , glDataFormat , glChannelType , newPaletteMemory);
		
		newPaletteMemory.position(palettePosition);
		paletteMemory = newPaletteMemory;
		
		deactivate();
		
	}
	
	/**
	 * Puts {@code writeThis} in the palette.
	 * 
	 * @param xIndex x index to write to
	 * @param yIndex y index to write to
	 * @param writeThis color to write in this palette 
	 */
	public void put(int xIndex , int yIndex , ColorPixel writeThis) {

		putCell(xIndex , yIndex , writeThis);

		try(MemoryStack stack = MemoryStack.stackPush()) {

			ByteBuffer imageDataAsPtr = stack.malloc(pixelSizeBytes);
			ColorPixel.buffer(imageDataAsPtr, writeThis, pixelSizeBytes);			
			imageDataAsPtr.flip();
			
			activate();
			glTexSubImage2D(GL_TEXTURE_2D , 0 , xIndex , yIndex , 1 , 1 , glDataFormat , glChannelType , imageDataAsPtr);
			deactivate();

		}

	}

	/**
	 * Writes {@code color} into the cell at the given indices of the CPU copy of this palette and marks it occupied, without sending it to
	 * the GPU. Call {@link #uploadRegion(int, int, int, int)} afterward.
	 *
	 * @param xIndex x index of the cell
	 * @param yIndex y index of the cell
	 * @param color color to write
	 */
	public void putCell(int xIndex , int yIndex , ColorPixel color) {

		int slot = yIndex * paletteWidth + xIndex;
		//the cell may already hold a color, so keep the color index in sync with its new color
		boolean wasOccupied = occupied.get(slot);
		if(wasOccupied) unindexSlot(slot);

		int position = paletteMemory.position();
		paletteMemory.position(slot * pixelSizeBytes);
		ColorPixel.buffer(paletteMemory , color , pixelSizeBytes);
		paletteMemory.position(position);

		occupied.set(slot);
		indexSlot(slot);

	}

	/**
	 * Frees the cell at the given indices of the CPU copy of this palette, writing the free cell color there, without sending it to the
	 * GPU. Call {@link #uploadRegion(int, int, int, int)} afterward. The two checkered background cells are never freed.
	 *
	 * @param xIndex x index of the cell
	 * @param yIndex y index of the cell
	 */
	public void clearCell(int xIndex , int yIndex) {

		int slot = yIndex * paletteWidth + xIndex;
		if(slot < 2) return;
		if(occupied.get(slot)) unindexSlot(slot);
		writeFreeColor(slot);
		occupied.clear(slot);
		if(slot < searchHint) searchHint = slot;

	}

	private void writeFreeColor(int slot) {

		//transparent where there is an alpha channel, otherwise white, which is what freed cells have always held
		byte free = channelsPerPixel % 2 == 0 ? 0 : (byte) 0xff;
		int base = slot * pixelSizeBytes;
		for(int i = 0 ; i < pixelSizeBytes ; i++) paletteMemory.put(base + i , free);

	}

	/**
	 * Sends a box of the CPU copy of this palette to the GPU texture, in one upload.
	 *
	 * @param leftX left x index of the box
	 * @param bottomY bottom y index of the box
	 * @param width width of the box
	 * @param height height of the box
	 */
	public void uploadRegion(int leftX , int bottomY , int width , int height) {

		if(width <= 0 || height <= 0) return;

		activate();
		//rows of the box are a whole palette row apart in the CPU copy
		int previousAlignment = glGetInteger(GL_UNPACK_ALIGNMENT);
		glPixelStorei(GL_UNPACK_ROW_LENGTH , paletteWidth);
		glPixelStorei(GL_UNPACK_ALIGNMENT , 1);
		nglTexSubImage2D(
			GL_TEXTURE_2D ,
			0 ,
			leftX ,
			bottomY ,
			width ,
			height ,
			glDataFormat ,
			glChannelType ,
			memAddress(paletteMemory , 0) + ((long) bottomY * paletteWidth + leftX) * pixelSizeBytes
		);

		glPixelStorei(GL_UNPACK_ROW_LENGTH , 0);
		glPixelStorei(GL_UNPACK_ALIGNMENT , previousAlignment);
		deactivate();

	}

	/**
	 * Returns the color of the cell at the given indices as it is displayed, packed as {@code 0xRRGGBBAA}, without allocating. One and two
	 * channel colors are gray, and colors without alpha are opaque.
	 *
	 * @param xIndex x index of a cell
	 * @param yIndex y index of a cell
	 * @return The displayed color of the cell.
	 */
	public int displayRGBA(int xIndex , int yIndex) {

		int base = (yIndex * paletteWidth + xIndex) * pixelSizeBytes;
		int first = Byte.toUnsignedInt(paletteMemory.get(base));
		return switch(channelsPerPixel) {
			case 1 -> first << 24 | first << 16 | first << 8 | 0xff;
			case 2 -> first << 24 | first << 16 | first << 8 | Byte.toUnsignedInt(paletteMemory.get(base + 1));
			case 3 -> first << 24 | Byte.toUnsignedInt(paletteMemory.get(base + 1)) << 16 | Byte.toUnsignedInt(paletteMemory.get(base + 2)) << 8 | 0xff;
			default ->
				first << 24 |
				Byte.toUnsignedInt(paletteMemory.get(base + 1)) << 16 |
				Byte.toUnsignedInt(paletteMemory.get(base + 2)) << 8 |
				Byte.toUnsignedInt(paletteMemory.get(base + 3));
		};

	}

	/**
	 * Returns whether the cell at the given indices holds a color.
	 *
	 * @param xIndex x index of a cell
	 * @param yIndex y index of a cell
	 * @return Whether the cell is occupied.
	 */
	public boolean isOccupied(int xIndex , int yIndex) {

		return occupied.get(yIndex * paletteWidth + xIndex);

	}

	/**
	 * Returns the number of cells up to and including the last occupied one, at least the two checkered background cells.
	 *
	 * @return Number of cells in use, counting free cells before the last occupied one.
	 */
	public int usedCellCount() {

		return Math.max(occupied.length() , 2);

	}

	/**
	 * Returns the occupied cells of this palette, one bit per row-major cell index. The result must not be modified.
	 *
	 * @return The occupied cells.
	 */
	public BitSet occupiedCells() {

		return occupied;

	}

	/**
	 * Frees every cell that is occupied but not set in {@code keep}, other than the two checkered background cells, then forgets the
	 * order colors were appended in, treating every occupied cell as appended in index order. Used when loading a palette whose cells
	 * were not filled in order. The GPU texture is updated.
	 *
	 * @param keep cells to keep occupied
	 */
	public void keepOnlyOccupied(BitSet keep) {

		for(int slot = occupied.nextSetBit(2) ; slot >= 0 ; slot = occupied.nextSetBit(slot + 1)) {

			if(!keep.get(slot)) clearCell(slot % paletteWidth , slot / paletteWidth);

		}

		resetAppendLog();
		uploadRegion(0 , 0 , paletteWidth , paletteHeight);

	}

	/**
	 * Makes the append order the occupied cells in index order and moves the search hint back to the start, so undo can only pop cells
	 * appended from now on in the expected order. Used after loading.
	 */
	public void resetAppendLog() {

		appendCount = 0;
		for(int slot = occupied.nextSetBit(2) ; slot >= 0 ; slot = occupied.nextSetBit(slot + 1)) {

			if(appendCount == appendLog.length) appendLog = Arrays.copyOf(appendLog , appendCount * 2);
			appendLog[appendCount++] = slot;

		}

		searchHint = 2;

	}

	/**
	 * Returns how many colors have been appended and not popped. Unlike a cell count, this changes only when colors are appended or
	 * popped, so undo can tell whether its colors are still the newest.
	 *
	 * @return Number of appended colors.
	 */
	public int appendCount() {

		return appendCount;

	}

	/**
	 * Returns the palette pixels referring to this palette are drawn with: the {@link PaletteSet#shown() shown} palette of its set if it
	 * is a project's primary visual palette, the display palette if it is a nonvisual layer type's data palette (see
	 * {@link NonVisualLayerPrototype}), otherwise this palette.
	 *
	 * @return The palette to draw with.
	 */
	public ArtboardPalette displayed() {

		PaletteSet set = this.set;
		if(set != null && set.primary().palette() == this) return set.shown().palette();
		return displayPalette != null ? displayPalette : this;

	}

	/**
	 * Returns whether this palette holds values which are drawn with the colors of a separate palette, as a layer type's data palette does.
	 *
	 * @return {@code true} if this palette has a display palette.
	 */
	public boolean hasDisplayPalette() {

		return displayPalette != null;

	}

	/**
	 * Returns the set this palette belongs to, or {@code null} if it is not one of a project's visual palettes.
	 *
	 * @return The palette set of this palette.
	 */
	public PaletteSet paletteSet() {

		return set;

	}

	/**
	 * Returns the layout deciding which cells this palette appends to and finds by color.
	 *
	 * @return The layout of this palette.
	 */
	public CellLayout layout() {

		return layout;

	}

	/**
	 * Sets the layout deciding which cells this palette appends to and finds by color, then rebuilds the color index.
	 *
	 * @param layout the new layout
	 */
	public void layout(CellLayout layout) {

		this.layout = Objects.requireNonNull(layout);
		reindex();

	}

	/**
	 * Rebuilds the color index from the occupied cells the layout lets be found, and moves the search hint back to the start. Call after
	 * the layout's rules change, such as a subregion being added or removed.
	 */
	public void reindex() {

		colorSlots.clear();
		for(int slot = occupied.nextSetBit(2) ; slot >= 0 ; slot = occupied.nextSetBit(slot + 1)) indexSlot(slot);
		searchHint = 2;

	}
		
	PalettePixel getColorByIndices(int xIndex , int yIndex) {
		
		return new PalettePixel(paletteMemory , xIndex , yIndex);
		
	}
	
	PalettePixel getColorByIndicesFromTexelBuffer(ByteBuffer texelBuffer , int xIndex , int yIndex) {
		
		return new PalettePixel(paletteMemory , xIndex , yIndex);
		
	}
	
	/**
	 * Scans the palette texture and attempts to find an instance of {@code colors} within the palette already. If none is found, the new
	 * color is put at the next open space. If {@code colors} is already in the palette, the indices is returned.
	 * 
	 * <B>Note:</B> Must be called from the render thread.
	 * 
	 * @param colors color to put or get from this palette
	 * @return Lookup pixel containing the x and y coordinates of {@code colors}.
	 */
	public LookupPixel putOrGetColors(ColorPixel colors) {
	
		LookupPixel indices = getIndicesOfColor(colors);
		if(indices != null) return indices;

		//no room for a new color, so use the closest existing one rather than overwriting anything
		int slot = append(colors);
		if(slot == -1) return getIndicesOfNearestColor(colors);
		return new IndexPixel(slot % paletteWidth , slot / paletteWidth);

	}

	/**
	 * Returns whether no cell is left that a new color could be appended to.
	 *
	 * @return Whether this palette has no room for new colors.
	 */
	public boolean isFull() {

		return nextFreeSlot() == -1;

	}

	/**
	 * Returns the indices of the color in this palette closest to {@code color}. The two checkered background colors are never
	 * returned.
	 *
	 * @param color the color to approximate
	 * @return Indices of the color closest to {@code color}.
	 */
	private LookupPixel getIndicesOfNearestColor(ColorPixel color) {

		if(!warnedFull) {

			syserrln("This palette is full, new colors will be replaced with the closest existing color.");
			warnedFull = true;

		}

		int nearest = 2;
		long nearestDistance = Long.MAX_VALUE;

		//starts at 2 to skip the background colors
		for(int i = occupied.nextSetBit(2) ; i >= 0 ; i = occupied.nextSetBit(i + 1)) {

			if(!layout.findable(this , i)) continue;
			int base = i * pixelSizeBytes;
			long distance = 0;
			for(int j = 0 ; j < channelsPerPixel ; j++) {

				int difference = Byte.toUnsignedInt(paletteMemory.get(base + j)) - Byte.toUnsignedInt(color.i(j));
				distance += difference * difference;

			}

			if(distance < nearestDistance) {

				nearestDistance = distance;
				nearest = i;

			}

		}

		return new IndexPixel(nearest % paletteWidth , nearest / paletteWidth);

	}
			
	/**
	 * Returns the indices of the given color in this palette, or <code>null</code> if it is not found. 
	 * <p>
	 * 	Every occupied cell the {@link #layout() layout} lets be found is searched, through an index, so cells written directly are found
	 * 	too. Cells of palette subregions are not found, so plain drawing never ties itself to a cell of the palette's texture.
	 * </p>
	 * 
	 * @param color the color to find
	 * @return The indices of {@code color} in this palette if found, or <code>null</code> otherwise.
	 */
	public LookupPixel getIndicesOfColor(ColorPixel color) {

		Integer slot = colorSlots.get(packColor(color));
		return slot == null ? null : new IndexPixel(slot % paletteWidth , slot / paletteWidth);

	}

	/**
	 * Packs the channels of {@code color} this palette uses into one {@code int}, the key for {@link #colorSlots}.
	 *
	 * @param color a color
	 * @return Packed form of {@code color}.
	 */
	private int packColor(ColorPixel color) {

		int packed = 0;
		for(int i = 0 ; i < channelsPerPixel ; i++) packed = (packed << 8) | Byte.toUnsignedInt(color.i(i));
		return packed;

	}

	/**
	 * Packs the color stored in the palette at {@code slot} the same way as {@link #packColor(ColorPixel)}.
	 *
	 * @param slot row-major slot index
	 * @return Packed form of the color at {@code slot}.
	 */
	private int packSlot(int slot) {

		int base = slot * pixelSizeBytes;
		int packed = 0;
		for(int i = 0 ; i < channelsPerPixel ; i++) packed = (packed << 8) | Byte.toUnsignedInt(paletteMemory.get(base + i));
		return packed;

	}

	/**
	 * Adds the color currently stored at {@code slot} to the color index, keeping the lowest slot if the color is already indexed. Cells
	 * the layout doesn't let be found are skipped.
	 *
	 * @param slot row-major index of an occupied cell
	 */
	private void indexSlot(int slot) {

		/*
		 * The checkered background slots are never found by color. Export hides them by zeroing their alpha, so a user color that happens
		 * to equal a checker color must get its own slot or it would vanish from exports. Background lookups use the slots directly.
		 */
		if(slot < 2 || !layout.findable(this , slot)) return;
		colorSlots.merge(packSlot(slot) , slot , Math::min);

	}

	/**
	 * Removes the color currently stored at {@code slot} from the color index, if that slot is the one indexed for it. Must be called
	 * before the slot is overwritten.
	 *
	 * @param slot row-major index of an occupied cell
	 */
	private void unindexSlot(int slot) {

		int key = packSlot(slot);
		Integer indexed = colorSlots.get(key);
		if(indexed == null || indexed != slot) return;

		colorSlots.remove(key);

		//a later slot may hold the same color, and it should still be found. Indexed slots are the lowest, so only look above this one.
		for(int i = occupied.nextSetBit(slot + 1) ; i >= 0 ; i = occupied.nextSetBit(i + 1)) if(packSlot(i) == key && layout.findable(this , i)) {

			colorSlots.put(key , i);
			return;

		}

	}
		
	/**
	 * Returns a read-only texel buffer for this palette.
	 * 
	 * @return Read-only texel buffer for this palette.
	 */
	public ByteBuffer texelData() {
		
		return paletteMemory.asReadOnlyBuffer();
		
	}
	
	/**
	 * Returns the channels per pixel of pixels of this palette.
	 * 
	 * @return Channels per pixel of pixels of this palette.
	 */
	public int channelsPerPixel() {
		
		return channelsPerPixel;
		
	}

	/**
	 * Returns width of this palette.
	 * 
	 * @return Width of this palette.
	 */
	public int width() {
		
		return paletteWidth;
		
	}

	/**
	 * Returns height of this palette.
	 * 
	 * @return Height of this palette.
	 */
	public int height() {
		
		return paletteHeight;
		
	}

	/**
	 * Returns the column of the lowest cell that might be free for appending.
	 *
	 * @return Column of the next free cell.
	 */
	public int currentCol() {

		return searchHint % paletteWidth;

	}

	/**
	 * Returns the row of the lowest cell that might be free for appending.
	 *
	 * @return Row of the next free cell.
	 */
	public int currentRow() {

		return searchHint / paletteWidth;

	}

	/**
	 * Sets the alpha channels of the background checkered colors to 0, making those colors invisible.
	 */
	public void hideCheckeredBackground() {
		
		if(channelsPerPixel == 1 || channelsPerPixel == 3) return;
		
		lighterCheckeredBackground[channelsPerPixel - 1] = 0;
		darkerCheckeredBackground[channelsPerPixel - 1] = 0;
		
		put(0 , 0 , new PalettePixel(darkerCheckeredBackground));
		put(1 , 0 , new PalettePixel(lighterCheckeredBackground));
		
	}

	/**
	 * Sets the alpha channels of the background checkered colors to 255, making those colors opaque.
	 */
	public void showCheckeredBackground() {

		if(channelsPerPixel == 1 || channelsPerPixel == 3) return;
		
		lighterCheckeredBackground[channelsPerPixel - 1] = -1;
		darkerCheckeredBackground[channelsPerPixel - 1] = -1;
		
		put(0 , 0 , new PalettePixel(darkerCheckeredBackground));
		put(1 , 0 , new PalettePixel(lighterCheckeredBackground));
		
	}
	
	/**
	 * Returns the most recently appended colors of this palette, oldest first.
	 *
	 * @param size the most colors to return
	 * @return List containing up to {@code size} of the newest appended colors.
	 */
	public List<ColorPixel> getColorsAsList(int size) {

		List<ColorPixel> pixels = new ArrayList<>();
		for(int i = Math.max(appendCount - size , 0) ; i < appendCount ; i++) {

			int position = appendLog[i] * pixelSizeBytes;
			ChannelBuffer color = new ChannelBuffer();
			for(byte j = 0 ; j < channelsPerPixel ; j++) color.i(j , paletteMemory.get(position + j));
			pixels.add(color);

		}

		return pixels;

	}
	
	/**
	 * Removes the most recently appended color from this palette, freeing its cell.
	 *
	 * @throws EmptyStackException if there is no appended color to remove from this palette.
	 */
	@RenderThreadOnly public void popRecentColor() {
		
		if(appendCount == 0) throw new EmptyStackException();

		int slot = appendLog[--appendCount];
		int x = slot % paletteWidth , y = slot / paletteWidth;
		clearCell(x , y);
		uploadRegion(x , y , 1 , 1);
		layout.popped(this , slot);
		
	}
	
	/**
	 * Renders this palette at the given position using the given camera.
	 * 
	 * @param camera camera to render with
	 * @param midX the x coordinate in world space to render this palette at
	 * @param midY the y coordinate in world space to render this palette at
	 */
 	@RenderThreadOnly public void render(CSSSCamera camera , float midX , float midY) {
		
 		CSSSShader textureShader = CSSSProject.theTextureShader();

 		transform.moveTo(midX , midY);
 		
 		glDisable(GL_BLEND);
 		vao.activate();
 		textureShader.activate();
 		textureShader.updatePassVariables(camera.projection() , camera.viewTranslation() , transform.translation);
 		this.activate();
 		
 		vao.draw();
 		glEnable(GL_BLEND);
 		
 		//undo changed active shader
 		CSSSProject.setTheCurrentShader(CSSSProject.thePaletteShader());
 		this.deactivate();
 		
	}
 	
 	/**
 	 * Converts the given world coordinates to pixel indices, which are stored in {@code destination}.
 	 * 
 	 * @param worldCoordinates array containing a world x and y coordinate
 	 * @param destination array to store pixel indices of the given coordinates
 	 */
 	public void worldCoordinateToPixelIndices(float[] worldCoordinates , int[] destination) { 
 		
 		Objects.requireNonNull(worldCoordinates);
 		Objects.requireNonNull(destination);
 		
 		destination[0] = (int)(worldCoordinates[0] - transform.leftX());
 		destination[1] = (int)(worldCoordinates[1] - transform.bottomY());
 		
 	}
 	
 	/**
 	 * Converts the given worlc coordinates into pixel indices, returning the result as an array.
 	 * 
 	 * @param worldCoordinates array containing a world x and y coordinate
 	 * @return Array containing pixel indices of the given coordinates.
 	 */
 	public int[]  worldCoordinateToPixelIndices(float[] worldCoordinates) {
 		
 		Objects.requireNonNull(worldCoordinates);
 		int[] destination = new int[2];
 		worldCoordinateToPixelIndices(worldCoordinates, destination);
 		return destination;
 		 	
 	}
 	
 	/**
 	 * Returns the position of this palette.
 	 * 
 	 * @return The position of this palette.
 	 */
 	public TransformPosition position() {
 		
 		return transform;
 		
 	}
	
 	/**
 	 * Returns the palette pixel at the given indices.
 	 * 
 	 * @param x x index of the palette pixel to get
 	 * @param y y index of the palette pixel to get
 	 * @return {@link ColorPixel} containing the color values in the palette at the given indices.
 	 */
 	public ColorPixel get(int x , int y) {
 		
 		return new PalettePixel(paletteMemory , x , y);
 		
 	}
 	
 	/**
 	 * Returns the palette pixel at the indices given by {@code indices}.
 	 * 
 	 * @param indices lookup pixel to use to retrieve color 
 	 * @return {@link ColorPixel} containing the color values in the palette at the given lookup pixel's indices.
 	 */
 	public ColorPixel get(LookupPixel indices) {
 		
 		//lookups are stored as bytes, so indices of 128 and above come back negative unless read unsigned
 		return get(indices.unsignedLookupX() , indices.unsignedLookupY());
 		
 	}
 	
	private void initializeCheckeredBackgroundColors() {
	
		if(channelsPerPixel == 2 || channelsPerPixel == 4) {
			
			for(int i = 0 ; i < channelsPerPixel - 1; i++) {
				
				darkerCheckeredBackground[i] = 77;
				lighterCheckeredBackground[i] = 115;
				
			}
			
			darkerCheckeredBackground[channelsPerPixel - 1] = -1;
			lighterCheckeredBackground[channelsPerPixel - 1] = -1;
			
		} else for(int i = 0 ; i < channelsPerPixel ; i++) {
			
			darkerCheckeredBackground[i] = 77;
			lighterCheckeredBackground[i] = 115;
			
		}
		
	}
	
	/**
	 * Dumps the palette to a file.
	 */
	@RenderThreadOnly public void dumpToFile() {
		
		if(!Engine.isDebug()) throw new IllegalStateException("This method can only be invoked in debug mode.");
		
 		File file = CSFolder.getRoot("debug").createFile("Palette Dump at " + LocalTime.now().toString().replaceAll(":", "_")).asFile();
		
 		try(FileOutputStream writer = new FileOutputStream(file)) {

// 			writer.getChannel().write(paletteMemory);
 			
 			ByteBuffer texels = org.lwjgl.system.MemoryUtil.memCalloc(paletteWidth * paletteHeight * channelsPerPixel);
 			
 			activate();

 			int graphicChannels = switch(channelsPerPixel) { 			
 				case 1 -> GL_RED;
 				case 2 -> GL_RG;
 				case 3 -> GL_RGB;
 				case 4 -> GL_RGBA;
 				default -> throw new IllegalArgumentException(); 			
 			};
 			 			
 			org.lwjgl.opengl.GL30C.glGetTexImage(GL_TEXTURE_2D , 0 , graphicChannels , GL_UNSIGNED_BYTE , texels);
 			
 			writer.getChannel().write(texels);
 			deactivate();
 			writer.flush();
 			
 			org.lwjgl.system.MemoryUtil.memFree(texels);
 			
 		} catch (FileNotFoundException e) {

 			e.printStackTrace();

		} catch (IOException e) {

			e.printStackTrace();
		}
 		 
		
	}
	
	@Override public void shutDown() {
		
		if(isFreed()) return;
		super.shutDown();
		vao.shutDown();
			
	}
	
	/**
	 * Class representing palette texture pixels. Instances are created by a palette and will be filled out according to the palette's state, such
	 * as channels per pixel.
	 */
	public class PalettePixel implements ColorPixel {

		private byte red , green , blue , alpha;
		
		PalettePixel(ByteBuffer paletteBuffer , int pixelXIndex , int pixelYIndex) {
						
			ByteBuffer slice = paletteBuffer.slice(
				(pixelYIndex * paletteWidth * pixelSizeBytes) + (pixelXIndex * pixelSizeBytes) , 
				pixelSizeBytes
			);
			
			for(int i = 0 ; i < channelsPerPixel ; i++) setByIndex(slice.get() , i);
					
		}
		
		PalettePixel(ByteBuffer source) {
			
			for(int i = 0 ; i < channelsPerPixel ; i++) setByIndex(source.get(), i);
			
		}
		
		/**
		 * Creates a new palette pixel from the given array. The values in the array are copied into this pixel from 
		 * {@code [0 , channelsPerPixel - 1]}, so the given array must have enough spaces to satisfy this.
		 * 
		 * @param channelValues array of channel values
		 */
		public PalettePixel(byte[] channelValues) {
		
			for(int i = 0 ; i < channelsPerPixel ; i++) setByIndex(channelValues[i] , i);
									
		}
		
		/**
		 * Creates a new palette pixel from the given byte values.
		 * 
		 * @param red red channel value
		 * @param green green channel value
		 * @param blue blue channel value
		 * @param alpha alpha channel value
		 */
		public PalettePixel(byte red , byte green , byte blue , byte alpha) {
			
			setByIndex(red , 0);
			setByIndex(green , 1);
			setByIndex(blue , 2);
			setByIndex(alpha , 3);
			
		}
		
		@Override public int compareTo(Pixel other) {
		
			if(other instanceof ColorPixel color) {
				
				for(int i = 0 ; i < channelsPerPixel ; i++) if(color.i(i) != i(i)) return -1;
				return 0;
				
			}
			
			return -1;
			
		}	
		
		/**
		 * Creates a new palette pixel frm the channel values of {@code other}.
		 * 
		 * @param other another palette pixel
		 */
		public PalettePixel(ColorPixel other) {
			
			this(other.r() , other.g() , other.b() , other.a());
			
		}
		
		/**
		 * Returns the color channel corresponding to {@code index}.
		 * 
		 * @return Color channel corresponding to {@code index}.
		 */
		public byte index(int index) {
			
			return switch(index) {
				case 0 -> red;
				case 1 -> green;
				case 2 -> blue;
				case 3 -> alpha;
				default -> throw new IllegalArgumentException(index + " is not a valid color channel index");
			};
			
		}
		
		/**
		 * Sets the color channel corresponding to {@code index} to {@code value}.
		 * 
		 * @param value a color value
		 * @param index channel index value
		 */
		public void setByIndex(byte value , int index) {
			
			switch(index) {
				case 0 -> red = value;
				case 1 -> green = value;
				case 2 -> blue = value;
				case 3 -> alpha = value;
			}
			
		}
		
		@Override public String toString() { 
			
			StringBuilder asString = new StringBuilder();
			asString.append("[Red: ");
			asString.append(Byte.toUnsignedInt(red));
			asString.append(", Green: ");
			asString.append(Byte.toUnsignedInt(green));
			asString.append(", Blue: ");
			asString.append(Byte.toUnsignedInt(blue));
			asString.append(", Alpha: ");
			asString.append(Byte.toUnsignedInt(alpha));
			asString.append("]");
		
			return asString.toString();
			
		}

		@Override public byte r() {

			return red;
			
		}

		@Override public byte g() {

			return green;
			
		}

		@Override public byte b() {

			return blue;
			
		}

		@Override public byte a() {

			return alpha;
			
		}

		@Override public short ur() {

			return (short)Byte.toUnsignedInt(red);
			
		}

		@Override public short ug() {

			return (short)Byte.toUnsignedInt(green);
			
		}

		@Override public short ub() {

			return (short)Byte.toUnsignedInt(blue);
			
		}

		@Override public short ua() {

			return (short)Byte.toUnsignedInt(alpha);
			
		}

		@Override public Pixel clone() {

			return new PalettePixel(red , green , blue , alpha);
			
		}

	}
	
}
 