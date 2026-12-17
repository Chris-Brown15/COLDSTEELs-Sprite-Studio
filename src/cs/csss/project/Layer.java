package cs.csss.project;

import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memAlloc;

import static org.lwjgl.util.lz4.LZ4.LZ4_compress_default;
import static org.lwjgl.util.lz4.LZ4.LZ4_decompress_safe;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;

import cs.csss.annotation.FreeAfterUse;
import cs.csss.annotation.Invalidated;
import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.LiveObject;
import cs.csss.editor.line.BezierLine;
import cs.csss.editor.line.CurveLine;
import cs.csss.editor.line.Line;
import cs.csss.editor.line.LinearLine;
import cs.csss.editor.line.PointLine;
import cs.csss.editor.shape.Ellipse;
import cs.csss.editor.shape.Rectangle;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.ColorPixel;
import sc.core.SCShutDown;

/**
 * 
 * Layers are containers of modifications of the Artboard. This class is the base class for all layer types.
 * 
 * <p>
 * 	All layers in Sprite Studio are purely-CPU, Java objects. They do not interact with native memory or VRAM at all. One extender of  {@code Layer} 
 * 	can be 'active' at a time. When any attempt to modify the current artboard is made, the active layer stores the modification. From there, if by
 *  the semantics of the layer, a visual change of the artboard should be made, the texture of the artboard is updated.
 * </p>
 * 
 * @author Chris Brown
 *
 */
public abstract class Layer implements SCShutDown {

	/**
	 * Writes the contents of {@code source} into {@code destination}. Each pixel will occupy two bytes in the destination and for any 
	 * pixels that are {@code null}, the values {@code (0 , 0)} are written.  
	 * 
	 * @param source a 2D array of layer pixels
	 * @param destination a destination for the layer pixels
	 */
	public static void toByteBuffer(LayerPixel[][] source , ByteBuffer destination) {
		
		int destPosition = destination.position();
		
		for(LayerPixel[] row : source) for(LayerPixel x : row) {
			
			if(x != null) destination.put((byte)x.lookupX).put((byte)x.lookupY);
			else destination.put((byte)0).put((byte)0);
			
		}
	
		destination.position(destPosition);
		
	}

	/**
	 * Writes the contents of {@code source} to a newly allocated {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} {@code ByteBuffer}, 
	 * returning the byte buffer after writing. 
	 * 
	 * @param source a 2D array of layer pixels
	 * @return {@code @FreeAfterUse ByteBuffer} destination for layer pixel data.
	 */
	public static @FreeAfterUse ByteBuffer toByteBuffer(LayerPixel[][] source) {
		
		ByteBuffer contents = memAlloc(source[0].length * source.length * IndexTexture.pixelSizeBytes);
		toByteBuffer(source , contents);
		return contents;
				
	}
	
	/**
	 * Dimensions of  the layer.
	 */
	public final int width , height;
	
	/**
	 * Whether this layer is locked. If so, it cannot be modified.
	 */
	protected boolean locked = false;

	/**
	 * Decides which pixels of a layer may be written, see {@link Layer#writeFilter(WriteFilter)}.
	 */
	public interface WriteFilter {

		/**
		 * Returns whether the pixel at {@code (x , y)} may be put or removed.
		 *
		 * @param x x index of a pixel
		 * @param y y index of a pixel
		 * @return Whether the pixel may be written.
		 */
		boolean canWrite(int x , int y);

	}

	//nullable, refuses writes to some pixels as if they were locked
	private WriteFilter writeFilter;
	
	/**
	 * Whether this layer is hiding. If so, its modifications are not visible on the owning artboard.
	 */
	protected boolean hiding = false;
	
	/**
	 * Name of this layer.
	 */
	public final String name;
	
	/**
	 * Palette corresponding to this layer.
	 */
	protected final ArtboardPalette palette;
	
	/**
	 * Internal layer data store.
	 */
	protected volatile LayerDataStore layerDataStore;
		
	/**
	 * Manager for shapes in this layer.
	 */
	protected volatile ShapeManager shapes = new ShapeManager();
	
	/**
	 * Manager for lines in this layer.
	 */
	protected volatile LineManager lines = new LineManager();

	//the tiles placed in this layer, oldest first. Only the render thread changes it
	private final ArrayList<TilePlacement> tilePlacements = new ArrayList<>(0);

	/**
	 * Constructs a layer with the given name, palette, width and height
	 * 
	 * @param name name of this layer
	 * @param palette palette pixels of this layer draw from
	 * @param width width of this layer
	 * @param height height of this layer
	 */
	public Layer(String name , ArtboardPalette palette , int width , int height) {
		
		this.width = width;
		this.height = height;
		this.name = name;
		this.palette = palette;
		
		layerDataStore = new AtomicLayerDataStore(width , height);
		
	}
	
	/**
	 * Puts the given pixel in this layer.
	 * 
	 * @param pixel a pixel to add
	 */
	public void put(LayerPixel pixel) {

		if(!canWrite(pixel.textureX , pixel.textureY)) return;
		layerDataStore.put(pixel);

	}
	
	/**
	 * Removes the pixel at the given indices from this layer. The layer must contain a modification at the given indices. 
	 * 
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 */
	public void remove(int xIndex , int yIndex) {
		
		assert containsModificationTo(xIndex, yIndex) : "This layer does not modify (" + xIndex + ", " + yIndex + ")";

		if(!canWrite(xIndex , yIndex)) return;
		layerDataStore.remove(xIndex, yIndex);
		
	}
	
	/**
	 * Removes the region whose bottom left coordinate is {@code (xIndex , yIndex)} and whose dimensions are {@code width} and 
	 * {@code height}.
	 * 
	 * @param xIndex x index of the bottom left corner of the region
	 * @param yIndex y index of the bottom left corner of the region
	 * @param width width of the region
	 * @param height height of the region
	 */
	public void remove(int xIndex , int yIndex , int width , int height) {

		if(locked) return;
		if(writeFilter == null) {

			layerDataStore.remove(xIndex, yIndex, width, height);
			return;

		}

		for(int y = yIndex ; y < yIndex + height ; y++) for(int x = xIndex ; x < xIndex + width ; x++) {

			if(writeFilter.canWrite(x , y) && layerDataStore.modifiesAtIndex(x , y)) layerDataStore.remove(x , y);

		}

	}

	/**
	 * Returns whether the pixel at {@code (x , y)} may be put or removed: this layer isn't locked and its write filter, if any, allows it.
	 *
	 * @param x x index of a pixel
	 * @param y y index of a pixel
	 * @return Whether the pixel may be written.
	 */
	public boolean canWrite(int x , int y) {

		return !locked && (writeFilter == null || writeFilter.canWrite(x , y));

	}

	/**
	 * Sets the filter deciding which pixels of this layer may be written. Pixels it refuses are treated as locked. Objects drawing
	 * themselves into the layer are not filtered.
	 *
	 * @param writeFilter {@code @Nullable} filter, or {@code null} to allow every pixel
	 */
	public void writeFilter(WriteFilter writeFilter) {

		this.writeFilter = writeFilter;

	}
	
	/**
	 * Returns whether this layer's modification at {@code (xIndex , yIndex)} is actively visible in the artboard.
	 * 
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 * @return {@code true} if this layer modifies the pixel at {@code (xIndex , yIndex)}.
	 */
	public boolean isModifying(int xIndex , int yIndex) {
		
		return !hiding && layerDataStore.modifiesAtIndex(xIndex, yIndex);
		
	}
		
	/**
	 * Returns whether this layer contains the modification at {@code (xIndex , yIndex)}.
	 * 
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 * @return {@code true} if this layer contains a modification at {@code (xIndex , yIndex)}.
	 */
	public final boolean containsModificationTo(int xIndex , int yIndex) {
		
		if(layerDataStore.modifiesAtIndex(xIndex, yIndex)) return true;
		return lines.lines.stream()
			.anyMatch(_ -> {
			
				return false;
			
			});
		
	}
	
	/**
	 * Puts {@code pixel} in this layer even if it is locked. Only for {@link LiveObject}s, which draw themselves into their layer and must
	 * be able to take themselves back out; brushes check the lock before changing them.
	 *
	 * @param pixel a pixel
	 */
	public void putForObject(LayerPixel pixel) {

		layerDataStore.put(pixel);

	}

	/**
	 * Removes the pixel at {@code (xIndex , yIndex)} even if this layer is locked. Only for {@link LiveObject}s, see
	 * {@link #putForObject(LayerPixel)}.
	 *
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 */
	public void removeForObject(int xIndex , int yIndex) {

		layerDataStore.remove(xIndex , yIndex);

	}

	/**
	 * Returns the pixel this layer modifies at {@code (xIndex , yIndex)}, or {@code null} if this layer does not modify that pixel.
	 * 
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 * @return Pixel at {@code (xIndex , yIndex)}, or {@code null} if this layer does not modify that pixel.
	 */
	public LayerPixel get(int xIndex , int yIndex) {

		assert xIndex >= 0 : xIndex + " is out of bounds.";
		assert xIndex < width : xIndex + " is out of bounds."; 
		assert yIndex >= 0 : xIndex + " is out of bounds.";
		assert yIndex < height : xIndex + " is out of bounds.";
		return layerDataStore.get(xIndex, yIndex);
		
	}

	/**
	 * Gets a region of layer pixels, where {@code (xIndex , yIndex)} is the bottom left pixel coordinate, and the region extends 
	 * {@code width} pixels 'rightward' and {@code height} pixels 'upward.' 
	 * 
	 * @param xIndex x index of a pixel
	 * @param yIndex y index of a pixel
	 * @param width width of the region
	 * @param height height of the region
	 * @return 2D array of layer pixels representing this layer's contents at the specified region.
	 */
	public LayerPixel[][] get(int xIndex , int yIndex , int width , int height) {
		
		checkParams(xIndex , yIndex , width , height);
		
		return layerDataStore.get(xIndex, yIndex, width, height);
		
	}
	
	/**
	 * Locks this layer, preventing {@linkplain Layer#put(LayerPixel) put()} from doing anything.
	 */
	public void lock() {
		
		locked = true;
		
	}

	/**
	 * Unlocks this layer, allowing {@linkplain Layer#put(LayerPixel) put()} to operate.
	 */
	public void unlock() {
		
		locked = false;
		
	}
	
	/**
	 * Switches the lock from {@code false} to {@code true} or {@code true} to {@code false}.
	 */
	public void toggleLock() {
		
		locked = !locked;
		
	}
	
	/**
	 * Sets the locked value of this layer directly, doing nothing else.
	 * 
	 * @param locked whether this layer is locked
	 */
	void setLock(boolean locked) {
		
		this.locked = locked;
		
	}
	
	/**
	 * Sets the hiding value of this layer directly, doing nothing else.
	 * 
	 * @param hiding whether this layer is hiding
	 */
	public void hiding(boolean hiding) {
		
		this.hiding = hiding;
		
	}
	
	/**
	 * Adds the given shape to this layer.
	 * 
	 * @param add a shape to add
	 * @throws IllegalArgumentException if {@code add}'s channels per pixel does not match this layer's channels per pixel.
	 */
	public void addShape(Shape add) {
		
		shapes.add(add);
		
	}
	
	/**
	 * Removes the given shape from this layer.
	 * 
	 * @param remove a shape to remove
	 * @throws IllegalArgumentException if {@code remove} is not in this layer. 
	 */
	public void removeShape(Shape remove) {
		
		if(!shapes.remove(remove)) throw new IllegalArgumentException("Shape not found in this layer.");
		
	}
	
	/**
	 * Returns whether this layer's shape manager contains {@code shape}.
	 * 
	 * @param shape a shape whose ownership by this layer is being checked 
	 * @return Whether this layer's shape manager contains {@code shape}.
	 * @throws NullPointerException if {@code shape} is <code>null</code>.
	 */
	public boolean containsShape(Shape shape) {
		
		Objects.requireNonNull(shape);		
		return shapes.contains(shape);
		
	}
	
	/**
	 * Invokes {@code callback} for each shape in this layer.
	 * 
	 * @param callback code to invoke for each shape.
	 */
	public void forEachShape(Consumer<Shape> callback) {
		
		shapes.shapes().forEach(callback);
		
	}
	
	/**
	 * Returns a stream over the ellipses in this layer.
	 * 
	 * @return Stream over the ellipses in this layer.
	 */
	public Stream<Ellipse> ellipsesStream() {
		
		return shapes.ellipses();
		
	}

	/**
	 * Returns a stream over the rectangles in this layer.
	 * 
	 * @return Stream over the rectangles in this layer.
	 */
	public Stream<Rectangle> rectanglesStream() {
		
		return shapes.rectangles();
		
	}

	/**
	 * Returns a stream over the shapes in this layer. 
	 * 
	 * @return Stream over the shapes in this layer.
	 */
	public Stream<Shape> shapesStream() {
		
		return shapes.shapes();
		
	}
		
	/**
	 * Returns an iterator over the ellipses in this layer.
	 * 
	 * @return Iterator over the ellipses in this layer.
	 */
	public Iterator<Ellipse> ellipsesIterator() {
		
		return shapes.ellipses().iterator();
		
	}

	/**
	 * Returns an iterator over the rectangles in this layer.
	 * 
	 * @return Iterator over the rectangles in this layer.
	 */
	public Iterator<Rectangle> rectanglesIterator() {
		
		return shapes.rectangles().iterator();
		
	}

	/**
	 * Returns an iterator over the shapes in this layer. 
	 * 
	 * @return Iterator over the shapes in this layer.
	 */
	public Iterator<Shape> shapesIterator() {
		
		return shapes.shapes().iterator();
		
	}
	
	/**
	 * Creates a new ellipse on this layer.
	 * 
	 * @param artboard artboard owning this layer
	 * @param width width of the ellipse's box
	 * @param height height of the ellipse's box
	 * @param borderColor the border color of the ellipse 
	 * @param fillColor the color of the fill of the ellipse
	 * @param fill whether to fill the ellipse
	 * @param formatColor whether to format the given colors for the resulting shape as documented in 
	 * 					  {@link Shape#formatColor(ColorPixel, cs.csss.engine.ChannelBuffer, int)}
	 * @return Newly created ellipse.
	 */
	public Ellipse newEllipse(
		Artboard artboard, 
		int width, 
		int height, 
		ColorPixel borderColor , 
		ColorPixel fillColor, 
		boolean fill, 
		boolean formatColor
	) {
		
		return shapes.newEllipse(artboard, width, height, borderColor , fillColor , palette().channelsPerPixel , fill, formatColor);
		
	}
	
	/**
	 * Creates a new rectangle on this layer.
	 * 
	 * @param artboard artboard owning this layer
	 * @param width width of the rectangle
	 * @param height height of the rectangle
	 * @param borderColor border color of the rectangle 
	 * @param fillColor color of the fill of the rectangle
	 * @param fill whether to fill the rectangle
	 * @param formatColor whether to format the given colors for the resulting shape as documented in 
	 * 					  {@link Shape#formatColor(ColorPixel, cs.csss.engine.ChannelBuffer, int)}
	 * @return Newly created rectangle.
	 */
	public Rectangle newRectangle(
		Artboard artboard, 
		int width, 
		int height, 
		ColorPixel borderColor , 
		ColorPixel fillColor, 
		boolean fill, 
		boolean formatColor
	) {
		
		return shapes.newRectangle(artboard, width, height, borderColor , fillColor , palette().channelsPerPixel , fill, formatColor);
		
	}
	
	/**
	 * Removes the given line from this layer.
	 * 
	 * @param remove a line to remove
	 * @throws IllegalArgumentException if {@code remove} is not in this layer. 
	 */
	public void removeLine(Line remove) {
		
		if(!lines.remove(remove)) throw new IllegalArgumentException("Line not found in this layer.");
		
	}
	
	/**
	 * Adds {@code line} to the list of lines for this layer. 
	 * 
	 * @param line a line to add
	 * @throws NullPointerException if {@code line} is <code>null</code>.
	 * @throws IllegalArgumentException if {@code line} is already in this layer.
	 */
	public void addLine(Line line) { 
		
		Objects.requireNonNull(line);
		
		if(containsLine(line)) throw new IllegalArgumentException("Line is already in this layer.");
		
		lines.add(line);
		
	}
	
	/**
	 * Invokes {@code callback} for each line in this layer.
	 * 
	 * @param callback code to invoke for each line.
	 */
	public void forEachLine(Consumer<Line> callback) {
		
		lines.lines().iterator().forEachRemaining(callback);
		
	}

	/**
	 * Returns a stream over the lines in this layer.
	 * 
	 * @return Stream over the lines in this layer.
	 */
	public Stream<Line> linesStream() {
		
		return lines.lines();
		
	}
	
	/**
	 * Returns a stream over linear lines in this layer.
	 * 
	 * @return Stream over linear lines in this layer.
	 */
	public Stream<LinearLine> linearLinesStream() {
		
		return lines.linearLines();
		
	}

	/**
	 * Returns a stream over bezier lines in this layer.
	 * 
	 * @return Stream over bezier lines in this layer.
	 */
	public Stream<BezierLine> bezierLinesStream() {
		
		return lines.bezierLines();
		
	}
	
	/**
	 * Returns an iterator over the lines in this layer.
	 * 
	 * @return Iterator over the lines in this layer.
	 */
	public Iterator<Line> linesIterator() {
		
		return lines.lines().iterator();
		
	}
	
	/**
	 * Returns an iterator over linear lines in this layer.
	 * 
	 * @return Iterator over linear lines in this layer.
	 */
	public Iterator<LinearLine> linearLinesIterator() {
		
		return lines.linearLines().iterator();
		
	}

	/**
	 * Returns an iterator over bezier lines in this layer.
	 * 
	 * @return Iterator over bezier lines in this layer.
	 */
	public Iterator<BezierLine> bezierLinesIterator() {
		
		return lines.bezierLines().iterator();
		
	}
	
	/**
	 * Returns whether this layer contains the given line.
	 * 
	 * @param contain line whose presence in this layer is being checked 
	 * @return Whether {@code contain} is in this layer.
	 * 
	 * @throws NullPointerException if {@code contain} is <code>null</code>.
	 */
	public boolean containsLine(Line contain) {
		
		return lines.contains(Objects.requireNonNull(contain));
		
	}
	
	/**
	 * Creates and returns a new linear line in this layer.
	 * 
	 * @param color color of the new line
	 * @return Newly created line.
	 * @throws NullPointerException if {@code color} is <code>null</code>.
	 */
	public LinearLine newLinearLine(ColorPixel color) {
		
		return lines.newLinearLine(Objects.requireNonNull(color));
		
	}
	
	/**
	 * Creates and returns a new bezier line in this layer.
	 * 
	 * @param color color of the new line
	 * @return Newly created line.
	 * @throws NullPointerException if {@code color} is <code>null</code>.
	 */
	public BezierLine newBezierLine(ColorPixel color) {
		
		return lines.newBezierLine(Objects.requireNonNull(color));
		
	}

	/**
	 * Creates and returns a new curve in this layer.
	 * 
	 * @param color color of the new curve
	 * @return Newly created curve.
	 * @throws NullPointerException if {@code color} is <code>null</code>.
	 */
	public CurveLine newCurveLine(ColorPixel color) {

		return lines.newCurveLine(Objects.requireNonNull(color));

	}

	/**
	 * Returns a stream over the lines of this layer shaped by control points: bezier lines and curves.
	 *
	 * @return Stream of point lines.
	 */
	public Stream<PointLine> pointLinesStream() {

		return lines.pointLines();

	}

	/**
	 * Returns an iterator over the lines of this layer shaped by control points: bezier lines and curves.
	 *
	 * @return Iterator of point lines.
	 */
	public Iterator<PointLine> pointLinesIterator() {

		return lines.pointLines().iterator();

	}

	/**
	 * Returns the number of shapes in this layer.
	 *
	 * @return Number of shapes.
	 */
	public int numberShapes() {

		return shapes.size();

	}

	/**
	 * Returns the shape at {@code index}, in the order shapes were added.
	 *
	 * @param index index of a shape
	 * @return The shape.
	 */
	public Shape shape(int index) {

		return shapes.get(index);

	}

	/**
	 * Returns the number of lines in this layer.
	 *
	 * @return Number of lines.
	 */
	public int numberLines() {

		return lines.lines.size();

	}

	/**
	 * Returns the line at {@code index}, in the order lines were added.
	 *
	 * @param index index of a line
	 * @return The line.
	 */
	public Line line(int index) {

		return lines.lines.get(index);

	}

	/**
	 * Returns the number of tiles placed in this layer.
	 *
	 * @return Number of placements.
	 */
	public int numberPlacements() {

		return tilePlacements.size();

	}

	/**
	 * Returns a tile placed in this layer. Placements are ordered oldest first, which is also bottom to top.
	 *
	 * @param index index of a placement
	 * @return The placement.
	 */
	public TilePlacement placement(int index) {

		return tilePlacements.get(index);

	}

	/**
	 * Returns the index of a placement in this layer's list.
	 */
	int indexOfPlacement(TilePlacement placement) {

		return tilePlacements.indexOf(placement);

	}

	/**
	 * Adds a placement to this layer's list at {@code index}, without drawing it.
	 */
	void insertPlacement(int index , TilePlacement placement) {

		tilePlacements.add(index , placement);

	}

	/**
	 * Removes a placement from this layer's list, without taking out its pixels, and returns the index it had.
	 */
	int removePlacement(TilePlacement placement) {

		int index = tilePlacements.indexOf(placement);
		tilePlacements.remove(index);
		return index;

	}

	/**
	 * Calls {@code callback} on every shape, then every line, then every placed tile, of this layer.
	 *
	 * @param callback function to call
	 */
	public void forEachObject(Consumer<LiveObject> callback) {

		for(int i = 0 ; i < numberShapes() ; i++) callback.accept(shape(i));
		for(int i = 0 ; i < numberLines() ; i++) callback.accept(line(i));
		for(int i = 0 ; i < tilePlacements.size() ; i++) callback.accept(tilePlacements.get(i));

	}

	/**
	 * Takes every shape and line of this layer out of its pixels, see {@link LiveObject#withdraw(Artboard, Layer)}.
	 *
	 * @param artboard the artboard owning this layer
	 */
	@RenderThreadOnly public void withdrawObjects(Artboard artboard) {

		forEachObject(object -> object.withdraw(artboard , this));

	}

	/**
	 * Puts every shape and line of this layer back into its pixels, drawing new ones, see
	 * {@link LiveObject#reapply(Artboard, Layer)}.
	 *
	 * @param artboard the artboard owning this layer
	 */
	@RenderThreadOnly public void showObjects(Artboard artboard) {

		forEachObject(object -> object.reapply(artboard , this));

	}
	
	/**
	 * Hides this layer, making all modifications it makes which are currently visible invisible. 
	 * 
	 * @param artboard the owning artboard
	 */
	public abstract void hide(Artboard artboard);
	
	/**
	 * Shows this layer, making any modifications that would be visible visible.
	 * 
	 * @param artboard the owning artboard
	 */
	public abstract void show(Artboard artboard);

	/**
	 * Iterates over each modification of this layer, accepting {@code callback} on each.
	 * 
	 * @param callback function to invoke for each modified pixel.
	 */
	public void forEachModification(Consumer<LayerPixel> callback) {
		
		layerDataStore.forEach(callback);
		
	}
	
	/**
	 * Abstract method for getting the size of individual elements of the layer. If this layer is a nonvisual layer, this method will return
	 * the size in bytes of elements of the layer. If the layer is a visual layer, this will return the number of channels of the pixel.
	 * 
	 * @return Abstract size of a pixel of this layer.
	 */
	public abstract int pixelSizeBytes();
	
	/**
	 * Returns {@code true} if this layer is currently hidden.
	 * 
	 * @return {@code true} if this layer is currently hidden.
	 */
	public abstract boolean hiding();

	/**
	 * Returns whether this layer is showing.
	 * 
	 * @return Whether this layer is showing.
	 */
	public abstract boolean showing();	
	
	/**
	 * Returns the palette used by this layer
	 * 
	 * @return This layer's palette.
	 */
	public final ArtboardPalette palette() {
		
		return palette;
		
	}

	/**
	 * Returns whether this layer is locked.
	 * 
	 * @return Whether this layer is locked.
	 */
	public boolean locked() {
		
		return locked;
		
	}
	
	/**
	 * Returns the number of positions this layer modifies. 
	 * 
	 * @return The number of positions this layer modifies.
	 */
	public int mods() {
		
		return layerDataStore.mods();
		
	}
	
	/**
	 * Copies this layer into {@code otherLayer}.
	 *  
	 * @param <T> type of another layer
	 * @param otherLayer a destination for copying
	 */
	public abstract  <T extends Layer> void copy(T otherLayer);
	
	/**
	 * Converts the contents of this layer to a {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} {@code ByteBuffer}. Unlike 
	 * {@link Layer#toByteBuffer(LayerPixel[][])}, this method copies both the positions in the layer of the layer pixels, and the lookup
	 * values of said pixels.  
	 * 
	 * @return {@code @FreeAfterUse ByteBuffer} containing the layer data of this layer.
	 */
	public final @FreeAfterUse ByteBuffer toByteBuffer() {
		
		ByteBuffer buffer = memAlloc(mods() * 10);
		forEachModification(px -> buffer.putInt(px.textureX).putInt(px.textureY).put((byte) px.lookupX).put((byte) px.lookupY));
		buffer.flip();
		return buffer;
		
	}
	
	/**
	 * Converts a region of this layer to a {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} {@code ByteBuffer}. The region starts
	 * at the given {@code (startingX , startingY)} position within the layer, and writes a region of {@code width} width and {@code height}
	 * height to a byte buffer which is returned.
	 * 
	 * @param startingX starting x coordinate for copy  
	 * @param startingY starting y coordinate for copy
	 * @param width width of the copied region
	 * @param height height of the copied region
	 * @return {@code @FreeAfterUse ByteBuffer} containing the specified region of layer data of this layer.
	 */
	public final @FreeAfterUse ByteBuffer toByteBuffer(int startingX , int startingY , int width , int height) {
		
		Objects.checkIndex(startingX, this.width);
		Objects.checkIndex(startingY, this.height);
		Objects.checkFromIndexSize(startingX, width, this.width);
		Objects.checkFromIndexSize(startingY, height, this.height);
		
		ByteBuffer buffer = memAlloc(width * height * IndexTexture.pixelSizeBytes);
		LayerPixel[][] contents = layerDataStore.get(startingX, startingY, width, height);
		toByteBuffer(contents , buffer);
		
		return buffer.rewind();
		
	}
	
	/**
	 * Converts the entire contents of this layer to the returned {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} {@code ByteBuffer}
	 * and encodes that buffer using the LZ4 library.
	 * 
	 * @return Compressed contents of this layer.
	 */
	public final @FreeAfterUse ByteBuffer encode() {
		
		//the output is no bigger than the input on purpose: data that doesn't compress makes LZ4 return 0, and the caller then saves the
		//layer uncompressed (see CTSPFile.writeLayerPixelData)
		//the buffer sizes are based on the fact that layer pixels are 10 bytes, 8 for position, and 2 for lookup
		ByteBuffer 	
			buffer = toByteBuffer() ,
			compress = memAlloc(mods() * 10);

		int bytes = LZ4_compress_default(buffer , compress);
		compress.limit(bytes);
		
		memFree(buffer);
		
		return compress;
		
	}
	
	/**
	 * Given a byte buffer that was prevously encoded using {@link Layer#encode() encode()}, this method decodes it and returns the result.
	 * The buffer passed to this method is {@link cs.csss.annotation.Invalidated @Invalidated}, do not use it again.
	 * 
	 * @param compressed {@code @Invalidated ByteBuffer} used to decode the contents of a layer.
	 * @return {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} {@code ByteBuffer} containing the decoded contents of this layer.
	 */
	public final @FreeAfterUse ByteBuffer decode(@Invalidated ByteBuffer compressed) {

		ByteBuffer decompressed = memAlloc((width * height) * 10);
		
		int bytes = LZ4_decompress_safe(compressed , decompressed);
				
		assert(bytes > 0);
		
		decompressed.limit(bytes);
				
		return decompressed;
				
	}
	
	protected void checkParams(int leftX , int bottomY , int width , int height) {
		
		if(width <= 0) throw new IllegalArgumentException("Width is not positive: " + width);
		if(height <= 0) throw new IllegalArgumentException("Height is not positive: " + height);
		Objects.checkIndex(leftX, this.width);
		Objects.checkIndex(bottomY , this.height);
		Objects.checkIndex(leftX + width , this.width + 1);
		Objects.checkIndex(bottomY + height, this.height + 1);
		
	}

	@Override public String toString() {
		
		return "Layer";
		
	}

	@Override public void shutDown() {
		
		if(isFreed()) return;

		shapes.shutDown();
		tilePlacements.clear();
		
	}

	@Override public boolean isFreed() {
		
		return shapes.isFreed();
		
	}
	
}
