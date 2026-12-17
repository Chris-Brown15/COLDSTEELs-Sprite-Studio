package cs.csss.project;

import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.LiveObject;
import cs.csss.editor.line.Line;
import cs.csss.editor.line.LinearLine;
import cs.csss.editor.line.PointLine;
import cs.csss.editor.shape.Ellipse;
import cs.csss.editor.shape.Rectangle;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.Engine;
import cs.csss.engine.Logging;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.TextRasterizer;
import cs.csss.engine.TextSettings;
import cs.csss.project.io.CTSP2File;
import cs.csss.project.io.CTSP2File.ArtboardShapesAndLinesChunk;
import cs.csss.project.io.CTSP2File.BezierChunk;
import cs.csss.project.io.CTSP2File.EllipseChunk;
import cs.csss.project.io.CTSP2File.LineChunk;
import cs.csss.project.io.CTSP2File.LinearChunk;
import cs.csss.project.io.CTSP2File.RectangleChunk;
import cs.csss.project.io.CTSP2File.ShapeChunk;
import cs.csss.project.io.CTSP2File.TextNoteChunk;
import cs.csss.project.io.CTSP3File;
import cs.csss.project.io.CTSP3File.ObjectCellsChunk;
import cs.csss.project.io.CTSP3File.SubregionChunk;
import cs.csss.project.io.CTSP3File.VariantChunk;
import cs.csss.project.io.CTSPFile;
import cs.csss.project.io.CTSPFile.AnimationChunk;
import cs.csss.project.io.CTSPFile.AnimationFrameChunk;
import cs.csss.project.io.CTSPFile.ArtboardChunk;
import cs.csss.project.io.CTSPFile.PaletteChunk;
import cs.csss.project.io.CTSPFile.VisualLayerDataChunk;
import cs.csss.project.io.ProjectSizeAndPositions;
import cs.csss.project.nvq.NVQProjectLoader;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.TagTypeDefinition;
import cs.csss.utils.CollisionUtils;
import cs.csss.utils.FloatReference;
import sc.core.SCDebugging;
import sc.core.SCShutDown;
import sc.core.graphics.SCOrthographicCamera;
import sc.core.utils.SCIntReferencer;
import net.ss.tiles.LoadedTileSet;
import net.ss.tiles.map.TileLayer;

/**
 * Contains all data about the currently in-use project. 
 * 
 * <p>
 * 	The project is responsible for containing the artboards, layers, and animations the user is currently working with. Most structural 
 * 	modifications such as adding, deleting objects, and moving objects is handled by this class. 
 * </p>
 * 
 * <p>
 * 	Artboards are graphically placed next to one another in rows. Each animation is its own row, and the animation taking up the greatest
 * 	width in pixels is the highest row. If an artboard is in two or more animations, it is rerendered for each animation it's in.
 * </p>
 * 
 */
public class CSSSProject implements SCShutDown {

	private static final PaletteShader thePaletteShader = new PaletteShader();
	private static final TextureShader theTextureShader = new TextureShader();
	private static CSSSShader currentShader = thePaletteShader;

	/**
	 * Initializes all shaders
	 */
	@RenderThreadOnly public static void initializeArtboardShaders() {

		SCDebugging.say("Palette shader initialization started.");
		thePaletteShader.initialize();
		SCDebugging.say("Palette shader initialized.");
		
		SCDebugging.say("Texture shader initialization started.");
		theTextureShader.initialize();
		SCDebugging.say("Texture shader initialized.");

	}

	/**
	 * Shuts down the shaders {@link #initializeArtboardShaders()} initialized, deleting their programs and freeing the native memory each
	 * keeps for uploading uniforms. Call once, as the program exits, while the render context still exists.
	 */
	@RenderThreadOnly public static void shutDownArtboardShaders() {

		thePaletteShader.shutDown();
		theTextureShader.shutDown();

	}
	
	/**
	 * Returns the shader used to render paletted images.
	 * 
	 * @return The single palette shader used to render paletted images.
	 */
	public static PaletteShader thePaletteShader() {
		
		return thePaletteShader;
		
	}
	
	/**
	 * Returns the shader used to render textures directly.
	 * 
	 * @return The shader used to render textures.
	 */
	public static TextureShader theTextureShader() {
				
		return theTextureShader;
		
	}
	
	/**
	 * Returns the current shader.
	 * 
	 * @return The current shader for artboards.
	 */
	public static CSSSShader currentShader() {
		
		return currentShader;
		
	}
	
	/**
	 * Sets the current shader to the given shader.
	 * 
	 * @param newCurrent new current shader
	 */
	public static void setTheCurrentShader(CSSSShader newCurrent) {
		
		currentShader = newCurrent;
		
	}
	
	private AtomicBoolean isFreed = new AtomicBoolean(false);
	
	private String name;

	private final Engine engine;
	
	private int channelsPerPixel = -1;
	
	private boolean freemoveMode = false , freemoveCheckCollisions = true;
	
	private ArtboardPalette visualPalette;
	//the visual palette and its variants, and whether the palette editor is open, drawing on the shown palette instead of artboards
	private PaletteSet paletteSet;
	private volatile boolean paletteEditing = false;
	//world units between the palette editor's canvas and the artboards to its right
	private static final int PALETTE_CANVAS_GAP = 32;

	private ArtboardCopier copier = new ArtboardCopier();
	
	private final List<Artboard> allArtboards = new ArrayList<>() , looseArtboards = new ArrayList<>();
	
	//loose artboards the user chose to put after the top row, by identity
	private final Set<Animation> appendedAnimations = Collections.newSetFromMap(new IdentityHashMap<>());
	private final Set<Artboard> appendedToTopRow = Collections.newSetFromMap(new IdentityHashMap<>());
	//increases whenever an artboard is added to or removed from allArtboards, so UIs can tell when to refresh lists of them
	private volatile int artboardListVersion = 0;
	private final List<Animation> animations = new ArrayList<>();
	private final List<VisualLayerPrototype> visualLayerPrototypes = new ArrayList<>();
	//enumerations, layer types and tag types of the nonvisual data
	private final NonVisualSchema nonVisualSchema = new NonVisualSchema();
	//deleted layer types, whose palettes old events may still read, so they're only freed when the project is
	private final List<NonVisualLayerPrototype> deletedLayerTypes = new ArrayList<>();
	//while loading a file from before NVQ, how many palette cells of dropped nonvisual shapes and lines each artboard had, per kind
	private final Map<Artboard , int[]> droppedObjectCells = new HashMap<>();
	//why part of the file this project was loaded from couldn't be loaded, or null
	private String loadProblem;
	//changed on the render thread and read by the UI, so iterating never sees a change part way through
	private final List<TextNote> textNotes = new CopyOnWriteArrayList<>();
	
	private final List<TileSet> tilesets = new ArrayList<>();
	private volatile TileSet currentTileSet = null;
	private final TileLibrary tileLibrary = new TileLibrary();
	//reused by removeTilePlacement
	private final ArrayList<TilePlacement> liftedPlacements = new ArrayList<>();
	
	private Artboard currentArtboard;
	private Animation currentAnimation;
	
	/**
	 * Creates a project.
	 * 
	 * @param engine the engine
	 * @param name the name of this project
	 * @param channelsPerPixel the channels per pixel of this project
	 */
	@RenderThreadOnly public CSSSProject(Engine engine , final String name , int channelsPerPixel) {

		this(engine , name , channelsPerPixel , ArtboardPalette.MAX_WIDTH , ArtboardPalette.MAX_HEIGHT);
		
	}
	
	/**
	 * Creates a project with the given palette dimensions.
	 * 
	 * @param engine the engine
	 * @param name the name of this project
	 * @param channelsPerPixel the channels per pixel of this project
	 * @param paletteWidth width of all palettes
	 * @param paletteHeight height of all palettes
	 */
	public CSSSProject(Engine engine , String name , int channelsPerPixel , int paletteWidth , int paletteHeight) {
		
		assert channelsPerPixel > 0 && channelsPerPixel <= 4 : channelsPerPixel + " is not a valid number of channels per pixel.";

		this.engine = engine;
		
		setName(name);
		this.channelsPerPixel = channelsPerPixel;
		
		visualPalette = new ArtboardPalette(channelsPerPixel , paletteWidth , paletteHeight);

	 	addVisualLayerPrototype(new VisualLayerPrototype("Default Layer"));
			
	}

	/**
	 * Creates a nwe projcet without specifying its channels per pixel.
	 * 
	 * @param engine the engine
	 * @param name the name of this project
	 */
	public CSSSProject(Engine engine , final String name) {
	
		this.engine = engine;
		
		setName(name);
		addVisualLayerPrototype(new VisualLayerPrototype("Default Layer"));		
				
	}
	
	/**
	 * Creates a new project by loading from the given {@link cs.csss.project.io.CTSPFile CTSPFile}.
	 * 
	 * @param engine the engine
	 * @param ctsp a loaded CTSP file
	 */
 	@RenderThreadOnly public CSSSProject(Engine engine , CTSPFile ctsp) {

 		this.engine = engine;
 		setName(ctsp.name());
 		channelsPerPixel = ctsp.channelsPerPixel();
 		
 		//layers
 		for(String x : ctsp.visualLayerNames()) addVisualLayerPrototype(new VisualLayerPrototype(x));
 		//nonvisual layers of files before NVQ, and their four palettes, aren't loaded; newer files hold their nonvisual data elsewhere

 		//palettes
 		visualPalette = loadPalette(ctsp.paletteChunks()[0]);
 		paletteSet = new PaletteSet(visualPalette);
 		
 		Logging.sysDebugln("Constructed Palettes");
 		
 		//artboards
 		for(ArtboardChunk x : ctsp.artboardChunks()) loadArtboard(x);
 		
 		Logging.sysDebugln("Constructed Artboards");
 		
 		//animations
 		for(AnimationChunk x : ctsp.animationChunks()) loadAnimation(x , ctsp.zeroTimeFramesAreOff());
 		
 		arrangeArtboards();
// 		arrangeArtboards();
 		
 	}
 	
 	@RenderThreadOnly public CSSSProject(Engine engine , CTSP2File ctsp2) {

 		this(engine , (CTSPFile)ctsp2);
 		
 		ArtboardShapesAndLinesChunk[] shapeAndLineChunks = ctsp2.artboardShapesAndLinesChunks();
 		
 		Logging.sysDebugln("Loading shapes and lines...");
 		
 		for(ArtboardShapesAndLinesChunk x : shapeAndLineChunks) {
 			
 			Artboard artboard = getArtboard(x.artboardName());
 			
 			loadEllipses(x, artboard); 			
 			loadRectangles(x, artboard); 			
 			loadLinearLines(x, artboard); 			
 			loadBezierLines(x, artboard);
 			
 		}
 		
 		forEachNonShallowCopiedArtboard(Artboard::showAllObjects);

 		for(TextNoteChunk x : ctsp2.textNoteChunks()) loadTextNote(x);
 		
 		Logging.sysDebugln("Done."); 		
 		
 	}

 	/**
	 * Creates a new project by loading from the given {@link CTSP3File}, which adds the layout of the palettes to a CTSP2 file.
	 *
	 * @param engine the engine
	 * @param ctsp3 a loaded CTSP3 file
	 */
	@RenderThreadOnly public CSSSProject(Engine engine , CTSP3File ctsp3) {

		this(engine , (CTSP2File) ctsp3);

		//objects were drawn before the palette's layout was known, so they come out and are drawn again once it is
		forEachNonShallowCopiedArtboard(Artboard::withdrawAllObjects);

		visualPalette.keepOnlyOccupied(BitSet.valueOf(ctsp3.primaryOccupied()));
		paletteSet.rename(paletteSet.primary() , ctsp3.primaryName());
		for(SubregionChunk x : ctsp3.subregions()) {

			paletteSet.addSubregion(paletteSet.subregions().size() , new Subregion(x.name() , x.leftX() , x.bottomY() , x.width() , x.height()));

		}

		paletteSet.primary().canvas().rebuild();

		int channels = visualPalette.channelsPerPixel();
		for(VariantChunk x : ctsp3.variants()) {

			PaletteSet.Entry entry = paletteSet.emptyPalette(x.name());
			ArtboardPalette palette = entry.palette();
			BitSet occupied = BitSet.valueOf(x.occupied());
			byte[] cells = x.cells() , channelValues = new byte[4];
			for(int slot = occupied.nextSetBit(2) ; slot >= 0 && (slot + 1) * channels <= cells.length ; slot = occupied.nextSetBit(slot + 1)) {

				System.arraycopy(cells , slot * channels , channelValues , 0 , channels);
				palette.putCell(slot % palette.width() , slot / palette.width() , palette.new PalettePixel(channelValues));

			}

			palette.uploadRegion(0 , 0 , palette.width() , palette.height());
			entry.canvas().rebuild();
			paletteSet.add(paletteSet.entries().size() , entry);

		}

		if(ctsp3.shownIndex() >= 0 && ctsp3.shownIndex() < paletteSet.entries().size()) paletteSet.show(ctsp3.shownIndex());

		for(ObjectCellsChunk x : ctsp3.objectCells()) {

			Artboard artboard;
			try {

				artboard = getArtboard(x.artboardName());

			} catch(IllegalArgumentException e) {

				continue;

			}

			short[] cells = x.cells();
			int[] next = {0};
			Consumer<LiveObject> assign = object -> {

				if(object instanceof Line asLine) asLine.cell(unpackCell(cells , next[0]++));
				else if(object instanceof Shape asShape) {

					asShape.borderCell(unpackCell(cells , next[0]++));
					asShape.fillCell(unpackCell(cells , next[0]++));

				}

			};

			//the file's order (see CTSP3File.forEachObjectInSaveOrder) puts each kind's nonvisual objects after its visual ones
			int[] dropped = droppedObjectCells.getOrDefault(artboard , new int[4]);
			for(Iterator<VisualLayer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().ellipsesIterator().forEachRemaining(assign);
			next[0] += dropped[0];
			for(Iterator<VisualLayer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().rectanglesIterator().forEachRemaining(assign);
			next[0] += dropped[1];
			for(Iterator<VisualLayer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().linearLinesIterator().forEachRemaining(assign);
			next[0] += dropped[2];
			for(Iterator<VisualLayer> layers = artboard.visualLayers() ; layers.hasNext() ; ) layers.next().pointLinesIterator().forEachRemaining(assign);

		}

		droppedObjectCells.clear();

		boolean appendedAny = false;
		for(String x : ctsp3.appendedToTopRow()) try {

			setAppendedToTopRow(getArtboard(x) , true);
			appendedAny = true;

		} catch(IllegalArgumentException e) {}

		for(String x : ctsp3.appendedAnimationsToTopRow()) for(Animation animation : animations) if(animation.name().equals(x)) {

			setAppendedToTopRow(animation , true);
			appendedAny = true;

		}

		if(appendedAny) arrangeArtboards();

		if(ctsp3.nvqDocument() != null) try {

			NVQProjectLoader.load(this , ctsp3.nvqDocument() , ctsp3.nvqEditorData());

		} catch(IOException | RuntimeException e) {

			//the rest of the project is still usable, so it opens without the nonvisual data rather than not at all
			e.printStackTrace();
			loadProblem = "The nonvisual data of " + name() + " couldn't be read, so the project opened without it: " + e.getMessage();

		}

		forEachNonShallowCopiedArtboard(artboard -> {

			artboard.forAllLayers(layer -> layer.forEachObject(LiveObject::forget));
			artboard.showAllObjects();

		});

		loadTileData(ctsp3);

	}

	//the cell at index of cells, or null if there is none or it is -1
	private static LookupPixel unpackCell(short[] cells , int index) {

		if(index >= cells.length || cells[index] < 0) return null;
		int packed = cells[index];
		return new IndexPixel(packed % 256 , packed / 256);

	}

 	/**
 	 * Initializes this project.
 	 */
	@RenderThreadOnly public void initialize() {
		
		visualPalette.initialize();
		paletteSet = new PaletteSet(visualPalette);

	}
	
	/**
	 * Deletes and removes all instances of the layer modeled by {@code layer} from the project.
	 * 
	 * @param layer layer to delete
	 */
	@RenderThreadOnly public void deleteVisualLayer(VisualLayerPrototype layer) {
		
		synchronized(allArtboards) {
			
			allArtboards.forEach(artboard -> {

				//deleting the layer for the source will delete it for all shallow copies so only delete sources.
				if(copier.isCopy(artboard)) return;

				VisualLayer removeThis = artboard.getVisualLayer(layer);
				//visual layers are only drawn while a visual layer is active
				if(!removeThis.hiding() && artboard.isActiveLayerVisual()) removeThis.hide(artboard);

				artboard.removeLayer(removeThis);
				//deleting a layer can't be undone, so its shapes are freed now; Shape.shutDown ignores repeat calls from old events
				removeThis.shutDown();

			});

			//shallow copies share layers but track their own active layer, so check every artboard
			allArtboards.forEach(artboard -> {

				if(!hasLayer(artboard , artboard.activeLayer())) artboard.switchToVisualLayers();

			});
			
			//makes the remove take place at a safe point
			Engine.THE_TEMPORAL.onTrue(() -> true, () -> visualLayerPrototypes.remove(layer));
			
		}
		
	}
	
	/**
	 * Adds a layer type to the project, and a layer of it to every artboard. {@link NonVisualSchema#layerTypeProblem} must have accepted
	 * the layer type.
	 *
	 * @param layerType a new layer type
	 */
	@RenderThreadOnly public void addLayerType(NonVisualLayerPrototype layerType) {

		layerType.initialize();
		nonVisualSchema.addLayerType(layerType);
		//shallow copies share their source's layers
		forEachNonShallowCopiedArtboard(artboard -> artboard.addNonVisualLayer(new NonVisualLayer(artboard , layerType)));

	}

	/**
	 * Deletes a tag type, and every tag of it on every artboard.
	 *
	 * @param tagType a tag type of this project
	 */
	public void deleteTagType(TagTypeDefinition tagType) {

		forEachNonShallowCopiedArtboard(artboard -> artboard.frameData().removeTagsOf(tagType));
		nonVisualSchema.removeTagType(tagType);

	}

	/**
	 * Returns why part of the file this project was loaded from couldn't be loaded, such as nonvisual data that failed to read.
	 *
	 * @return A message for the user, or {@code null} if everything loaded.
	 */
	public String loadProblem() {

		return loadProblem;

	}

	/**
	 * Returns the enumerations, layer types and tag types of this project's nonvisual data.
	 *
	 * @return The nonvisual schema.
	 */
	public NonVisualSchema nonVisualSchema() {

		return nonVisualSchema;

	}

	/**
	 * Deletes a nonvisual layer from all artboards in the project, using the given prototype to as the identifier for which layer to remove.
	 *
	 * @param layer a prototype to identify which layers to remove
	 */
	@RenderThreadOnly public void deleteNonVisualLayer(NonVisualLayerPrototype layer) {
		
		synchronized(allArtboards) {
			
			allArtboards.forEach(artboard -> {
				
				if(copier.isCopy(artboard)) return;
				
				NonVisualLayer removed = artboard.getNonVisualLayer(layer);
				artboard.removeLayer(removed);
				//see deleteVisualLayer
				removed.shutDown();

			});

			//a nonvisual layer is only drawn while it is active, so redraw the visual layers for artboards that were showing it
			allArtboards.forEach(artboard -> {

				if(hasLayer(artboard , artboard.activeLayer())) return;

				artboard.switchToVisualLayers();
				if(copier.isCopy(artboard)) return;
				artboard.setToCheckeredBackground();
				artboard.showAllNonHiddenVisualLayers();

			});
			
			Engine.THE_TEMPORAL.onTrue(() -> true, () -> nonVisualSchema.removeLayerType(layer));
			deletedLayerTypes.add(layer);
			
		}
		
	}
	
	private static boolean hasLayer(Artboard artboard , Layer layer) {

		for(Iterator<Layer> layers = artboard.layers() ; layers.hasNext() ; ) if(layers.next() == layer) return true;
		return false;

	}

	/* Animation Methods */
	
	/**
	 * Appends the given artboard to the current animation
	 * 
	 * @param artboard an artboard
	 * @return The newly added animation frame.
	 */
	@RenderThreadOnly public AnimationFrame appendArtboardToCurrentAnimation(Artboard artboard) {
		
		int index = appendArtboardToCurrentAnimationDontArrange(artboard);
		arrangeArtboards();
		return currentAnimation.getFrame(index);
		
	}	
	
	/**
	 * Appends the given artboard to the given animation.
	 * 
	 * @param animation animation to append an artboard to
	 * @param artboard artboard to append to an animation 
	 * @return Newly created frame.
	 */
	@RenderThreadOnly public AnimationFrame appendArtboardToAnimation(Animation animation , Artboard artboard) {
		
		Objects.requireNonNull(animation);
		Objects.requireNonNull(artboard);
		
		int index = appendArtboardToAnimationDontArrange(animation , artboard);
		arrangeArtboards();
		return animation.getFrame(index);
		
	}
	
	/**
	 * 
	 * @param artboard
	 * @return Index of the newly added frame
	 */
	private int appendArtboardToCurrentAnimationDontArrange(Artboard artboard) {

		boolean wasLoose = looseArtboards.remove(artboard);

		int index = currentAnimation.numberFrames();
		
		if(wasLoose) {
			
			currentAnimation.appendArtboard(artboard);
			
		} else {
			
			final Future<Artboard> artboardFuture = engine.renderer().make(() -> copier.copy(artboard));
			Artboard shallowCopy = null;
			
			try {

				shallowCopy = artboardFuture.get();
				
			} catch (InterruptedException | ExecutionException e) {

				//shouldn't happen
				e.printStackTrace();
				
			}
			
			assert shallowCopy != null;
			
			currentAnimation.appendArtboard(shallowCopy);
			allArtboards.add(shallowCopy);
			artboardListVersion++;
			
		}		

		return index;
		
	}
	
	private int appendArtboardToAnimationDontArrange(Animation animation , Artboard artboard) {

		boolean wasLoose = looseArtboards.remove(artboard);
		
		int index = animation.numberFrames();
		
		if(wasLoose) {
			
			animation.appendArtboard(artboard);
			
		} else {
			
			Future<Artboard> make = engine.renderer().make(() -> copier.copy(artboard));
			Artboard shallowCopy = null;
			
			try {
			
				shallowCopy = make.get();
			
			} catch (InterruptedException | ExecutionException e) {
				
				//Shouldn't happen
				e.printStackTrace();
			
			}
			
			assert shallowCopy != null;
			
			animation.appendArtboard(shallowCopy);
			allArtboards.add(shallowCopy);
			artboardListVersion++;
			
		}		
		
		return index;
		
	}
	
	private Optional<Artboard> removeArtboardFromAnimation(Animation animation , int index) {

		AnimationFrame removedArtboardsFrame = animation.removeFrame(index);
		
		boolean wasShallow = copier.isCopy(removedArtboardsFrame.board);
		if(wasShallow) {

			deleteArtboard(removedArtboardsFrame.board);
			return Optional.empty();

		}

		//if the removed frame is a source of other shallow copies, we look through each animation until we find a shallow copy that
		//was made from the removed one. In that case, we replace the shallow copy with the original.
		if(copier.isSource(removedArtboardsFrame.board)) for(Animation x : animations) for(int i = 0 ; i < x.frames.size() ; i++) {

			AnimationFrame iterFrame = x.frames.get(i);

			if(copier.isCopy(iterFrame.board) && copier.getSourceOf(iterFrame.board) == removedArtboardsFrame.board) {

				x.replaceFrame(i , removedArtboardsFrame.board);
				deleteArtboard(iterFrame.board);
				//the source now lives in another animation, so it is not loose
				return Optional.empty();

			}

		}

		return Optional.of(removedArtboardsFrame.board);
		
	}
	
	/**
	 * Removes the given artboard from the current animation.
	 * 
	 * @param artboard an artboard
	 */
	@RenderThreadOnly public void removeArtboardFromCurrentAnimation(Artboard artboard) {
		
		removeArtboardFromCurrentAnimation(currentAnimation.indexOf(artboard));
		
	}
	
	/**
	 * Removes the animation frame at the given index from the current animation.
	 * 
	 * @param frameIndex index of an animation frame for the current animation
	 */
	@RenderThreadOnly public void removeArtboardFromCurrentAnimation(int frameIndex) {

		removeFrameFromAnimation(currentAnimation , frameIndex);
		
	}
	
	/**
	 * Removes the animation frame at the given index from {@code animation}. The artboard becomes loose again, unless it was a shallow copy, which is
	 * deleted, or a source of shallow copies in another animation, in which case it takes the place of one of them.
	 * 
	 * @param animation an animation of this project
	 * @param frameIndex index of a frame of {@code animation}
	 */
	@RenderThreadOnly public void removeFrameFromAnimation(Animation animation , int frameIndex) {

		Optional<Artboard> removed = removeArtboardFromAnimation(animation , frameIndex);		
		if(removed.isPresent()) looseArtboards.add(removed.get());		
		arrangeArtboards();
		
	}
	
	/**
	 * Deletes the current animation from the application. No artboards are deleted, only the animation object itself.
	 */
	@RenderThreadOnly public void deleteAnimation() {

		removeAnimation(currentAnimation);

	}

	/**
	 * Returns whether {@code animation} could be renamed to {@code name}: the name must not be blank and no other animation may use it.
	 *
	 * @param animation an animation of this project
	 * @param name a possible new name
	 * @return Whether {@code name} is usable for {@code animation}.
	 */
	public boolean canRenameAnimation(Animation animation , String name) {

		if(name.isBlank()) return false;

		for(Animation x : animations) if(x != animation && x.name().equals(name)) return false;
		return true;

	}

	/**
	 * Renames {@code animation}.
	 *
	 * @param animation an animation of this project
	 * @param name the new name
	 */
	public void renameAnimation(Animation animation , String name) {

		animation.setName(name);

	}

	/**
	 * Removes {@code animation} from this project. No artboards are deleted; artboards in the animation become loose again, and shallow
	 * copies in it are deleted.
	 *
	 * @param animation an animation of this project
	 */
	@RenderThreadOnly public void removeAnimation(Animation animation) {

		Optional<Artboard> results;

		while(animation.numberFrames() > 0) {

			results = removeArtboardFromAnimation(animation , 0);
			if(results.isPresent()) looseArtboards.add(results.get());

		}

		animations.remove(animation);
		setAppendedToTopRow(animation , false);
		if(currentAnimation == animation) currentAnimation = null;

		arrangeArtboards();

	}
	
	/**
	 * Renders all artboards with the given shader.
	 * 
	 * @param shader a shader to use for rendering
	 */
	@RenderThreadOnly public void renderAllArtboards(CSSSShader shader) {

		renderAllArtboards(shader , true);

	}

	/**
	 * Renders all artboards for an exported image: their pixels only, without shapes that have not been rasterized, which are editing aids
	 * and not part of the art.
	 *
	 * @param shader a shader to use for rendering
	 */
	@RenderThreadOnly public void renderAllArtboardsForExport(CSSSShader shader) {

		renderAllArtboards(shader , false);

	}

	@RenderThreadOnly private void renderAllArtboards(CSSSShader shader , boolean drawShapes) {

		forEachArtboard(artboard -> renderArtboard(shader , artboard , drawShapes ? engine.camera() : null));
		//the palette editor shows the palette being edited beside the artboards, which are only copied from there
		if(paletteEditing && drawShapes) renderArtboard(shader , paletteSet.shown().canvas() , null);

	}

	@RenderThreadOnly private void renderArtboard(CSSSShader shader , Artboard artboard , SCOrthographicCamera camera) {

		//visual layers are drawn with whichever of the project's palettes is shown, and an active nonvisual layer's values over them
		artboard.drawWithUnderlay(shader , camera);

	}

	/**
	 * Returns the visual palette and its variants.
	 *
	 * @return The palette set of this project.
	 */
	public PaletteSet paletteSet() {

		return paletteSet;

	}

	/**
	 * Returns whether the palette editor is open, in which case the shown palette's {@link PaletteArtboard} is the current artboard and is
	 * drawn beside the artboards.
	 *
	 * @return Whether the palette is being edited.
	 */
	public boolean paletteEditing() {

		return paletteEditing;

	}

	/**
	 * Opens or closes the palette editor. Closing it recomputes colors blended from the palette if it was edited, once, rather than after
	 * every stroke.
	 *
	 * @param editing whether the palette editor is open
	 */
	@RenderThreadOnly public void paletteEditing(boolean editing) {

		if(editing == paletteEditing) return;
		if(editing) placePaletteCanvases();
		paletteEditing = editing;
		if(!editing && paletteSet.takeEdited()) refreshArtboardsAfterPaletteEdit(visualPalette);

	}

	/**
	 * Moves the canvas of every palette to the left of all artboards, its top level with the highest artboard's top, so the palette editor
	 * shows it beside them without overlapping. With no artboards it is centered on the origin.
	 */
	@RenderThreadOnly public void placePaletteCanvases() {

		float left = Float.POSITIVE_INFINITY , top = Float.NEGATIVE_INFINITY;
		synchronized(allArtboards) {

			for(Artboard x : allArtboards) {

				left = Math.min(left , x.leftX());
				top = Math.max(top , x.topY());

			}

		}

		for(PaletteSet.Entry x : paletteSet.entries()) {

			PaletteArtboard canvas = x.canvas();
			if(left == Float.POSITIVE_INFINITY) canvas.moveTo(0 , 0);
			else canvas.translate((int) (left - PALETTE_CANVAS_GAP - canvas.width() - canvas.leftX()) , (int) (top - canvas.topY()));

		}

	}

	/**
	 * Invokes {@code callback} for every artboard in the scene: all artboards, as {@link #forEachArtboard(Consumer)} does, and then the
	 * shown palette's canvas while the palette editor is open.
	 *
	 * @param callback consumer of an artboard
	 */
	public void forEachArtboardInScene(Consumer<Artboard> callback) {

		forEachArtboard(callback);
		if(paletteEditing) callback.accept(paletteSet.shown().canvas());

	}
	
	/**
	 * Draws every text note that is not hidden, over the artboards.
	 *
	 * @param projection projection matrix of the camera
	 * @param view view matrix of the camera
	 */
	@RenderThreadOnly public void renderTextNotes(Matrix4f projection , Matrix4f view) {

		for(TextNote x : textNotes) x.render(projection , view);

	}

	/**
	 * Adds a text note to this project.
	 *
	 * @param note a note
	 */
	@RenderThreadOnly public void addTextNote(TextNote note) {

		Objects.requireNonNull(note);
		if(!textNotes.contains(note)) textNotes.add(note);

	}

	/**
	 * Removes a text note from this project without freeing it.
	 *
	 * @param note a note of this project
	 */
	@RenderThreadOnly public void removeTextNote(TextNote note) {

		textNotes.remove(note);

	}

	/**
	 * Returns the text notes of this project, in the order they were added.
	 *
	 * @return Unmodifiable view of the text notes.
	 */
	public List<TextNote> textNotes() {

		return Collections.unmodifiableList(textNotes);

	}

	/**
	 * Returns whether {@code note} is a text note of this project.
	 *
	 * @param note a note
	 * @return {@code true} if {@code note} is in this project.
	 */
	public boolean hasTextNote(TextNote note) {

		return textNotes.contains(note);

	}
	
	/**
	 * Arranges all artboards in the applicaton, with {@link ArtboardLayout}. The longest row is at the top and bounds the others, which hold as many 
	 * animations as fit side by side, with loose artboards where there is room left. The frames of an animation touch each other.
	 */
	@RenderThreadOnly public void arrangeArtboards() {
		
	 	engine.renderer().post(() -> {

	 		List<Animation> placedAnimations = new ArrayList<>();
	 		List<Artboard> placedLoose;
	 		synchronized(looseArtboards) {
	 			
	 			placedLoose = new ArrayList<>(looseArtboards);
	 			
	 		}
	 		
	 		List<ArtboardLayout.Item> items = new ArrayList<>();
	 		for(Animation x : animations) {
	 			
	 			placedAnimations.add(x);
	 			items.add(new ArtboardLayout.Item(x.getTotalWidth() , x.getMaxFrameHeight() , true , appendedAnimations.contains(x)));
	 			
	 		}
	 		
	 		for(Artboard x : placedLoose) items.add(new ArtboardLayout.Item(x.width() , x.height() , false , appendedToTopRow.contains(x)));
	 		
	 		ArtboardLayout.Result result = ArtboardLayout.arrange(items , ArtboardLayout.settings());
	 		
	 		for(int i = 0 ; i < placedAnimations.size() ; i++) {
	 			
	 			Animation animation = placedAnimations.get(i);
	 			int left = result.left()[i] , top = result.top()[i];
	 			
	 			//frames side by side with no gap, aligned to the top of the row. moveTo takes the midpoint, which artboards compute with integer halves of their size
	 			for(AnimationFrame frame : animation.frames) {
	 				
	 				Artboard board = frame.board;
	 				board.moveTo(left + board.width() / 2 , top - board.height() + board.height() / 2);
	 				left += board.width();
	 				
	 			}
	 			
	 		}
	 		
	 		for(int i = 0 ; i < placedLoose.size() ; i++) {
	 			
	 			Artboard board = placedLoose.get(i);
	 			int index = placedAnimations.size() + i;
	 			board.moveTo(result.left()[index] + board.width() / 2 , result.top()[index] - board.height() + board.height() / 2);
	 			
	 		}
	 			 		
	 	});
		
	}
	
	/**
	 * Returns whether {@code animation} is set to follow the top row when the artboards are arranged.
	 * 
	 * @param animation an animation
	 * @return Whether {@code animation} is appended to the top row.
	 */
	public boolean isAppendedToTopRow(Animation animation) {
		
		synchronized(appendedAnimations) {
			
			return appendedAnimations.contains(animation);
			
		}
		
	}
	
	/**
	 * Sets whether {@code animation} follows the top row when the artboards are arranged. This does not arrange them.
	 * 
	 * @param animation an animation
	 * @param appended whether it is appended to the top row
	 */
	public void setAppendedToTopRow(Animation animation , boolean appended) {
		
		synchronized(appendedAnimations) {
			
			if(appended) appendedAnimations.add(animation);
			else appendedAnimations.remove(animation);
			
		}
		
	}
	
	/**
	 * Returns whether {@code artboard} is set to follow the top row when the artboards are arranged.
	 * 
	 * @param artboard a loose artboard
	 * @return Whether {@code artboard} is appended to the top row.
	 */
	public boolean isAppendedToTopRow(Artboard artboard) {
		
		synchronized(appendedToTopRow) {
			
			return appendedToTopRow.contains(artboard);
			
		}
		
	}
	
	/**
	 * Sets whether {@code artboard}, if loose, follows the top row when the artboards are arranged. This does not arrange them.
	 * 
	 * @param artboard a loose artboard
	 * @param appended whether it is appended to the top row
	 */
	public void setAppendedToTopRow(Artboard artboard , boolean appended) {
		
		synchronized(appendedToTopRow) {
			
			if(appended) appendedToTopRow.add(artboard);
			else appendedToTopRow.remove(artboard);
			
		}
		
	}
	
	/**
	 * Invokes {@code callback} on each animation of this project
	 * 
	 * @param callback code to invoke
	 */
	public void forEachAnimation(Consumer<Animation> callback) {
		
		animations.forEach(callback);
		
	}
	
	/**
	 * Returns an iterator over the animations of this project.
	 * 
	 * @return Iterator over the animations of this project.
	 */
	public Iterator<Animation> animations() {
		
		return animations.iterator();
		
	}

	/**
	 * Returns an iterator over all artboards of this project.
	 * 
	 * @return Iterator over all artboards of this project.
	 */
	public Iterator<Artboard> allArtboards() {
		
		return allArtboards.iterator();
		
	}

	/**
	 * Invokes {@code callback} on each visual layer prototype of this project
	 * 
	 * @param callback code to invoke
	 */
	public void forEachVisualLayerPrototype(Consumer<VisualLayerPrototype> callback) {
		
		visualLayerPrototypes.forEach(callback);
		
	}

	/**
	 * Invokes {@code callback} on each nonvisual layer prototype of this project
	 * 
	 * @param callback code to invoke
	 */
	public void forEachNonVisualLayerPrototype(Consumer<NonVisualLayerPrototype> callback) {

		nonVisualSchema.layerTypes().forEach(callback);

	}

	/**
	 * Returns an iterator over all nonvisual layer prototypes of this project.
	 *
	 * @return Iterator over all nonvisual layer prototypes of this project.
	 */
	public Iterator<NonVisualLayerPrototype> nonvisualLayers() {

		return nonVisualSchema.layerTypes().iterator();

	}
	
	/**
	 * Returns an iterator over all visual layer prototypes of this project.
	 * 
	 * @return Iterator over all visual layer prototypes of this project.
	 */
	public Iterator<VisualLayerPrototype> visualLayers() {
		
		return visualLayerPrototypes.iterator();
		
	}
	
	/**
	 * Invokes {@code callback} for all existing artboards, including shallow copies.
	 * 
	 * @param callback consumer of an artboard
	 */
	public void forEachArtboard(Consumer<Artboard> callback) {
		
		synchronized(allArtboards) {
			
			allArtboards.forEach(callback);
			
		}
		
	}

	/**
	 * Invokes {@code callback} for each artboard that is a shallow copy of {@code source}. 
	 * 
	 * <p>
	 * 	A shallow copy of an artboard is produced when an existing artboard is added to an animation while it is already in a different
	 * 	one. Shallow copies share graphics resources with their sources, so changes made to a source or shallow copy reflect on all the
	 * 	other shallow copies and source.
	 * </p>
	 * 
	 * @param source a source artboard
	 * @param callback code to invoke for each shallow copy
	 */
	public void forEachCopyOf(Artboard source , Consumer<Artboard> callback) {
		
		copier.forEachCopyOf(source , callback);
		
	}
	
	/**
	 * Invokes {@code callback} for all artboards that are shallow copies.
	 * 
	 * @param callback code to invoke
	 */
	public void forEachShallowCopy(Consumer<Artboard> callback) {
		
		copier.forEachCopy(callback);
		
	}
	
	/**
	 * Invokes {@code callback} for each palette whose background cells are drawn: the visual palette. Nonvisual layer types draw over the
	 * art, so their palettes have no background to show or hide.
	 *
	 * @param callback code to invoke
	 */
	public void forEachPalette(Consumer<ArtboardPalette> callback) {

		callback.accept(visualPalette);

	}

	/**
	 * Returns the number of channels per pixel for visual layers for this project.
	 * 
	 * @return Number of channels per pixel for visual layers.
	 */
	public int channelsPerPixel() {
		
		return channelsPerPixel;
		
	}
	
	/**
	 * Gets a visual layer prototype at the given index.
	 * 
	 * @param index index of a visual layer prototype within the list of visual layer prototypes
	 * @return VisualLayerPrototype at the given index.
	 */
	public VisualLayerPrototype visualLayerPrototype(int index) {
		
		return visualLayerPrototypes.get(index);
		
	}
	
	/**
	 * Returns the number of visual layer prototypes in this project.
	 * 
	 * @return Number of visual layer prototypes.
	 */
	public int numberVisualLayers() {
		
		return visualLayerPrototypes.size();
		
	}

	/**
	 * Returns the number of nonvisual layer prototypes in this project.
	 * 
	 * @return Number of nonvisual layer prototypes.
	 */
	public int numberNonVisualLayers() {

		return nonVisualSchema.layerTypes().size();

	}

	/**
	 * Returns the number of animations in this project.
	 * 
	 * @return Number of animations.
	 */
	public int numberAnimations() {
		
		return animations.size();
		
	}
	
	/**
	 * Gets the index of the given artboard in the list of all artboards for this project.
	 * 
	 * @param artboard an artboard whose index is being queried 
	 * @return Index of {@code artboard} in this project.
	 * @throws NullPointerException if {@code artboard} is <code>null</code>.
	 * @throws IllegalStateException if {@code artboard} is not in the list of all artboards.
	 */
	public int getArtboardIndex(Artboard artboard) {
		
		Objects.requireNonNull(artboard);
		
		synchronized(allArtboards) {
			
			int indexOf = allArtboards.indexOf(artboard);
			if(indexOf == -1) throw new IllegalStateException("Artboard is not in the list of all artboards, which should be impossible.");
			return indexOf;
		
		}
		
	}
	
	/**
	 * Returns the artboard the given world coordinates fall into, or {@code null} if none does.
	 *
	 * @param worldX x world coordinate
	 * @param worldY y world coordinate
	 * @return Artboard containing the given point, or {@code null}.
	 */
	public Artboard artboardAt(float worldX , float worldY) {

		synchronized(allArtboards) {

			for(Artboard x : allArtboards) if(x.isCursorInBounds(worldX , worldY)) return x;
			return null;

		}

	}

	/**
	 * Sets this project's current artboard to whichever artboard the given cursor world coordinates fall into. This will not change the
	 * current artboard if none is under the cursor.
	 * 
	 * @param cursorWorldX x world coordinate of the cursor 
	 * @param cursorWorldY y world coordinate of the cursor 
	 */
	public void setCurrentArtboardByMouse(float cursorWorldX , float cursorWorldY) {

		if(paletteEditing) return;

		synchronized(allArtboards) {
			
			for(Artboard x : allArtboards) if(x.isCursorInBounds(cursorWorldX , cursorWorldY)) { 
				
				currentArtboard = x;
				return;
				
			}
		
		}
		
	}
	
	/**
	 * Returns the current artboard, which is the shown palette's {@link PaletteArtboard} while the palette editor is open.
	 *
	 * @return The current artboard.
	 */
	public Artboard currentArtboard() {

		return paletteEditing ? paletteSet.shown().canvas() : currentArtboard;

	}
	
	/**
	 * Sets the current artboard.
	 * 
	 * @param currentArtboard new current artboard
	 */
	public void currentArtboard(Artboard currentArtboard) {
		
		this.currentArtboard = currentArtboard;
		
	}

	/**
	 * Returns the current animation.
	 * 
	 * @return The current animation.
	 */
	public Animation currentAnimation() {
		
		return currentAnimation;
		
	}

	/**
	 * Sets the current animation.
	 * 
	 * @param newCurrent new current animation
	 */
	public void currentAnimation(Animation newCurrent) {
		
		this.currentAnimation = newCurrent;
		
	}
	
	/**
	 * Sets the name of this project.
	 * 
	 * @param name new name for this project
	 */
	public void setName(String name) {
		
		this.name = name.strip();
		
	}
		
	/**
	 * Gets the name of this project.
	 * 
	 * @return Name of this project.
	 */
	public String name() {
		
		return name;
		
	}
	
	/**
	 * Gets the channels per pixel of the current layer for the current artboard. If no artboard is active, returns 4.
	 * 
	 * @return The number of channels per pixel of the current layer for the current artboard, or 4 if none is active.
	 */
	public int getChannelsPerPixelOfCurrentLayer() {

		if(paletteEditing) return channelsPerPixel;
		
		if(currentArtboard != null) {
			
			if(currentArtboard.activeLayer() instanceof VisualLayer) return channelsPerPixel;
			//nonvisual values are stored as the four bytes of their 32 bit pattern
			else return 4;

		} else return channelsPerPixel;

	}
	
	/**
	 * Invokes {@code callback} for each loose artboard.
	 * <p>
	 * 	A loose artboard is an artboard that is not in any animation. they would be the artboards at the bottom of the project, below any
	 * 	animations.
	 * </p>
	 * 
	 * @param callback code to invoke
	 */
	public void forEachLooseArtboard(Consumer<Artboard> callback) {
		
		looseArtboards.forEach(callback);
		
	}
	
	/**
	 * Returns an iterator over the loose artboards of this project.
	 * 
	 * @return Iterator over the loose artboards
	 */
	public Iterator<Artboard> looseArtboards() {
		
		return looseArtboards.iterator();
		
	}
	
	/**
	 * Invokes {@code callback} for each artboard in this project that is not a shallow copy of another artboard. This includes loose artboards 
	 * (artboards that are not in any animation), and nonloose artboards.
	 * 
	 * @param callback code to invoke
	 */
	public void forEachNonShallowCopiedArtboard(Consumer<Artboard> callback) {
		
		synchronized(allArtboards) {
			
			allArtboards.stream().filter(artboard -> !copier.isCopy(artboard)).forEach(callback);
			
		}
		
	}	
	
	/**
	 * Returns an iterator over only the artboards in the project that are not shallow copies.
	 * 
	 * @return Iterator over artboards that are not shallow copies.
	 */
	public Iterator<Artboard> nonShallowCopiedArtboards() {
		
		return allArtboards.stream().filter(artboard -> !copier.isCopy(artboard)).iterator();
		
	}
	
	/**
	 * Given some animation, {@code callback} is invoked for each artboard of the project which is a valid candidate for being added to the
	 * animation. An artboard is valid if it is the same dimensions as artboards already in the animation, and it is not already in the 
	 * animation. If no artboard is in the animation, all nonshallow artboards are valid.
	 * 
	 * @param animation an animation
	 * @param callback code to invoke for each valid artboard for {@code animation}
	 */
	public void forValidArtboardsForAnimation(Animation animation , Consumer<Artboard> callback) {
		
		forEachNonShallowCopiedArtboard(artboard -> {

			if(isValidArtboardForAnimation(animation , artboard)) callback.accept(artboard);

		});

	}

	/**
	 * Returns whether {@code artboard} can be added to {@code animation}. Valid artboards are not shallow copies, are not already in the
	 * animation, have no shallow copy in the animation, and have the same dimensions as the animation's frames, unless it has none.
	 *
	 * @param animation an animation
	 * @param artboard an artboard
	 * @return {@code true} if {@code artboard} can be added to {@code animation}.
	 */
	public boolean isValidArtboardForAnimation(Animation animation , Artboard artboard) {

		if(copier.isCopy(artboard)) return false;
		if(animation.frameWidth() != 0 && (animation.hasArtboard(artboard) || !animation.matchesDimensions(artboard))) return false;

		//an artboard whose alias is in this animation can't be added again
		for(AnimationFrame frame : animation.frames) {

			if(copier.isCopy(frame.board) && copier.getSourceOf(frame.board) == artboard) return false;

		}

		return true;

	}

	/**
	 * Returns the index of the frame of {@code animation} that shows {@code artboard}, either itself or a shallow copy of it, or
	 * {@literal -1} if no frame does.
	 *
	 * @param animation an animation
	 * @param artboard an artboard that is not a shallow copy
	 * @return Index of a frame showing {@code artboard}, or {@literal -1}.
	 */
	public int indexOfFrameShowing(Animation animation , Artboard artboard) {

		for(int i = 0 ; i < animation.frames.size() ; i++) {

			Artboard board = animation.frames.get(i).board;
			if(board == artboard || (copier.isCopy(board) && copier.getSourceOf(board) == artboard)) return i;

		}

		return -1;

	}
	
	/**
	 * Returns whether the given artboard is a shallow copy of another.
	 * 
	 * @param artboard an artboard
	 * @return {@code true} if {@code artboard} is a shallow copy of another artboard.
	 */
	public boolean isCopy(Artboard artboard) {
		
		return copier.isCopy(artboard);
		
	}

	/**
	 * Returns whether the given artboard is a source of other shallow artboards. Artboards that are themselves shallow and artboards that
	 * have not been used to create other artboards will return {@code false}.
	 * 
	 * @param artboard an artboard
	 * @return {@code true} if {@code artboard} is a source for shallow copy of another artboard.
	 */
	public boolean isSource(Artboard isSource) {
		
		return copier.isSource(isSource);
		
	}
	
	/**
	 * Given some shallow copied artboard, returns it's source. 
	 * 
	 * @param copy a shallow copied artboard
	 * @return The source artboard for the copy.
	 */
	public Artboard getSource(Artboard copy) {
		
		return copier.getSourceOf(copy);
		
	}
	
	/**
	 * Deletes the memory of {@code artboard} and removes it from this project permanently.
	 * 
	 * @param artboard an artboard to remove
	 */
	@RenderThreadOnly public void deleteArtboard(Artboard artboard) {

		removeArtboard(artboard);
		artboard.shutDown();
		
	}	
	
	/**
	 * Removes {@code artboard} from this project but does not shut down its memory. If the removed artboard is a source for shallow copies, the copies
	 * are shut down.
	 * 
	 * @param artboard artboard to remove
	 * @throws NullPointerException if {@code artboard} is <code>null</code>.
	 */
	@RenderThreadOnly public void removeArtboard(Artboard artboard) {
		
		Objects.requireNonNull(artboard);
		forgetTileUse(artboard);
		//like removing an animation frame, the artboard after the removed one becomes current, or the one before it if it was the last
		if(artboard == currentArtboard) currentArtboard = neighborOfRemoved(artboard);

		synchronized(allArtboards) {
			
			allArtboards.remove(artboard);
			artboardListVersion++;

		}

		boolean wasLoose;
		synchronized(looseArtboards) { 
	
			wasLoose = looseArtboards.remove(artboard);
		
		}
		
		if(!wasLoose) {

			removeArtboardFromAnimation(artboard);			
			
			if(copier.isSource(artboard)) {
				
				List<Artboard> copies = shallowCopiesOf(artboard);
				while(!copies.isEmpty()) {
				
					Artboard copy = copies.remove(0);					
					removeArtboardFromAnimation(copy);
					copier.removeCopy(copy);
					allArtboards.remove(copy);
					artboardListVersion++;
					copy.shutDown();
				
				}
				
			} else if (copier.isCopy(artboard)) { 
				
				copier.removeCopy(artboard);
				artboard.shutDown();
				
			}
		
		}
		
		arrangeArtboards();
	
	}
	
	/**
	 * Returns the artboard after {@code artboard} in the list of all artboards, or the one before it if it is last, skipping the shallow 
	 * copies that are removed along with it. Returns <code>null</code> if no other artboard would be left.
	 */
	private Artboard neighborOfRemoved(Artboard artboard) {

		List<Artboard> removedToo = shallowCopiesOf(artboard);

		synchronized(allArtboards) {

			int index = allArtboards.indexOf(artboard);
			for(int i = index + 1 ; i < allArtboards.size() ; i++) if(!removedToo.contains(allArtboards.get(i))) return allArtboards.get(i);
			for(int i = index - 1 ; i >= 0 ; i--) if(!removedToo.contains(allArtboards.get(i))) return allArtboards.get(i);

		}

		return null;

	}

	/**
	 * Returns a number that changes whenever an artboard is added to or removed from this project, including shallow copies.
	 * 
	 * @return Version of the list of artboards.
	 */
	public int artboardListVersion() {

		return artboardListVersion;

	}

	@RenderThreadOnly public AnimationFrame removeArtboardFromAnimation(Artboard removeFromAnim) {
		
		for(Animation x : animations) {
			
			int indexOf = x.indexOf(removeFromAnim);
			if(indexOf == -1) continue;
			
			return x.removeFrame(indexOf);
			
		}
		
		return null;
		
	}
	
	/**
	 * Returns a {@link List} of the shallow copies of the given artboard.
	 * 
	 * @param source an artboard whose shallow copies are being queried
	 * @return {@link List} over the artboards that are a shallow copy of {@code source}.
	 * @throws NullPointerException if {@code source} is <code>null</code>.
	 * @throws IllegalArgumentException if {@code source} is not a source artboard.
	 */
	public List<Artboard> shallowCopiesOf(Artboard source) {
		
		List<Artboard> copies = new ArrayList<>();
		if(isSource(source)) copier.copiesOf(Objects.requireNonNull(source)).forEachRemaining(artboard -> copies.add(artboard));
		return copies;
		
	}
	
	/**
	 * Returns whether this project currently has a reference to {@code searchFor}.
	 * 
	 * @param searchFor artboard to search for.
	 * @return Whether this project currently has a reference to {@code searchFor}.
	 * @throws NullPointerException if {@code searchFor} is <code>null</code>.
	 */
	public boolean containsArtboard(Artboard searchFor) {
		
		return allArtboards.contains(Objects.requireNonNull(searchFor));
		
	}
	
	/**
	 * Returns the current palette. If no artboard is active, the visual palette is returned.
	 * 
	 * @return The current palette for the the active layer of the active artboard.
	 */
	public ArtboardPalette currentPalette() {

		if(paletteEditing) return paletteSet.shown().palette();
		if(currentArtboard == null || currentArtboard.isActiveLayerVisual()) return visualPalette;
		else return currentArtboard.activeLayer().palette();
		
	}
	
	/**
	 * Returns the visual palette.
	 * 
	 * @return The single visual palette for this project.
	 */
	public ArtboardPalette visualPalette() {

		return visualPalette;

	}

	/**
	 * Recomposites every artboard that may display colors blended from {@code palette}, which go stale when a color in it is edited.
	 * Blends only come from the visual palette of projects with an alpha channel, so edits to other palettes need no refresh; their
	 * pixels point at the edited slot directly.
	 *
	 * @param palette a palette that was just edited
	 */
	@RenderThreadOnly public void refreshArtboardsAfterPaletteEdit(ArtboardPalette palette) {

		if(palette != visualPalette || channelsPerPixel % 2 != 0) return;

		//shallow copies share their source's image, so refreshing the sources covers them
		forEachNonShallowCopiedArtboard(artboard -> {

			if(artboard.isActiveLayerVisual()) artboard.refreshImage();

		});

	}
	
	/**
	 * Gets an artboard by the given name. 
	 *  
	 * @param name name of an artboard
	 * @return An artboard of the given name.
	 * @throws IllegalArgumentException if the given name does not belong to any artboard
	 */
	public synchronized Artboard getArtboard(final String name) throws IllegalArgumentException {
		
		for(Artboard x : allArtboards) if(x.name.equals(name)) return x;
		throw new IllegalArgumentException(name + " does not name an artboard");
		
	}
	
	/* Artboard Copy Methods */
	
	/**
	 * Calculates and returns the number of artboards that are not shallow copies. 
	 * 
	 * @return Number of artboards that are not shallow copies.
	 */
	public int getNumberNonCopiedArtboards() {
		
		SCIntReferencer counter = new SCIntReferencer(0);
		allArtboards.stream().filter(artboard -> !copier.isCopy(artboard)).forEach(_ -> counter.mutate(x -> x + 1));
		return counter.get();
		
	}
	
	/**
	 * Creates a new artboard.
	 * 
	 * @param name name of the artboard
	 * @param width width of the artboard
	 * @param height height of the artboard
	 * @return The new Artboard.
	 */
	@RenderThreadOnly public Artboard createArtboard(String name , int width , int height) {

		return createArtboard(name , width, height , true);
		
	}
	
	/**
	 * Creates a new artboard.
	 * 
	 * @param name name of the artboard
	 * @param width width of the artboard
	 * @param height height of the artboard
	 * @param setCheckeredBackground whether to set the checkered background
	 * @return The new Artboard.
	 */
	@RenderThreadOnly public Artboard createArtboard(String name , int width , int height , boolean setCheckeredBackground) {

		Artboard artboard = createArtboardDontArrange(uniqueArtboardName(name) , width , height , setCheckeredBackground);
		arrangeArtboards();
		return artboard;
		
	}
	
	/**
	 * Creates a new artboard but does not rearrange artboards.
	 * 
	 * @param name name of the artboard
	 * @param width width of the artboard
	 * @param height height of the artboard
	 * @param setCheckeredBackground whether to set the texture to a checkered background
	 * @return The new Artboard
	 */
	private Artboard createArtboardDontArrange(String name , int width , int height , boolean setCheckeredBackground) {

		Artboard newArtboard = new Artboard(name , width , height , setCheckeredBackground);
		
		forEachVisualLayerPrototype(vlP -> {
			
			VisualLayer layer = new VisualLayer(newArtboard , visualPalette , vlP);
			newArtboard.addVisualLayer(layer);
			
		});
		
		forEachNonVisualLayerPrototype(nvlP -> {
			
			newArtboard.addNonVisualLayer(new NonVisualLayer(newArtboard , nvlP));
		
		});
		
		addLooseArtboardDontArrange(newArtboard);
		
		return newArtboard;
		
	}
	
	/**
	 * Creates a new artboard with a default name.
	 * 
	 * @param name name of the artboard
	 * @param width width of the artboard
	 * @param height height of the artboard
	 * @return The new Artboard.
	 */
	@RenderThreadOnly public Artboard createArtboard(int width , int height) {

		return createArtboard(nextDefaultArtboardName() , width , height);

	}

	/**
	 * Returns whether any artboard of this project, other than shallow copies, which share their source's name, is named {@code name}.
	 *
	 * @param name a possible artboard name
	 * @return Whether {@code name} is in use.
	 */
	private boolean isArtboardNameTaken(String name) {

		return isArtboardNameTaken(name , null);

	}

	/**
	 * Same as {@link #isArtboardNameTaken(String)}, but {@code ignored} does not count as using the name.
	 */
	private boolean isArtboardNameTaken(String name , Artboard ignored) {

		synchronized(allArtboards) {

			for(Artboard x : allArtboards) if(x != ignored && !copier.isCopy(x) && x.name.equals(name)) return true;

		}

		return false;

	}

	/**
	 * Returns whether {@code artboard} could be renamed to {@code name}: the name must not be blank and no other artboard may use it.
	 *
	 * @param artboard an artboard of this project, or a shallow copy of one
	 * @param name a possible new name
	 * @return Whether {@code name} is usable for {@code artboard}.
	 */
	public boolean canRenameArtboard(Artboard artboard , String name) {

		if(name.isBlank()) return false;
		return !isArtboardNameTaken(name , copier.isCopy(artboard) ? copier.getSourceOf(artboard) : artboard);

	}

	/**
	 * Renames {@code artboard}, and its shallow copies, which share its name. If another artboard already uses {@code name}, a number in
	 * parentheses is added, as for new artboards.
	 *
	 * @param artboard an artboard of this project, or a shallow copy of one
	 * @param name the new name
	 * @return The name the artboard ended up with.
	 */
	public String renameArtboard(Artboard artboard , String name) {

		Artboard source = copier.isCopy(artboard) ? copier.getSourceOf(artboard) : artboard;

		int suffix = 2;
		if(isArtboardNameTaken(name , source)) while(isArtboardNameTaken(name + " (" + suffix + ")" , source)) suffix++;
		final String unique = isArtboardNameTaken(name , source) ? name + " (" + suffix + ")" : name;

		source.name = unique;
		copier.forEachCopyOf(source , copy -> copy.name = unique);
		return unique;

	}

	/**
	 * Returns {@code desired} if no artboard uses it, otherwise {@code desired} followed by the first free number in parentheses.
	 * Artboard names must be unique because saved projects refer to artboards by name.
	 *
	 * @param desired the preferred name
	 * @return A name no artboard uses.
	 */
	private String uniqueArtboardName(String desired) {

		if(!isArtboardNameTaken(desired)) return desired;

		int suffix = 2;
		while(isArtboardNameTaken(desired + " (" + suffix + ")")) suffix++;
		return desired + " (" + suffix + ")";

	}

	/**
	 * Returns the lowest unused number at or above the number of artboards, as a name.
	 *
	 * @return Default name for a new artboard.
	 */
	private String nextDefaultArtboardName() {

		int number = getNumberNonCopiedArtboards();
		while(isArtboardNameTaken(String.valueOf(number))) number++;
		return String.valueOf(number);

	}
	
	/**
	 * Creates a loose artboard from each region of {@code source}. See {@link Artboard#copyRegion(String, Artboard, CSSSProject, int, int,
	 * int, int) Artboard.copyRegion} for what is copied. The artboard of the region at index {@code i} is named {@code baseName} followed
	 * by {@code i + 1}, made unique. Artboards are not rearranged.
	 *
	 * @param source artboard to break apart
	 * @param baseName start of the names of the new artboards
	 * @param regions regions of {@code source}, each as {@code {leftX , bottomY , width , height}} in pixel indices
	 * @param skipEmpty whether to skip regions in which no layer of {@code source} has a pixel
	 * @return The new artboards, in the order of their regions, with {@code null} in place of each skipped region.
	 */
	@RenderThreadOnly public List<Artboard> breakApart(Artboard source , String baseName , List<int[]> regions , boolean skipEmpty) {

		List<Artboard> pieces = new ArrayList<>();

		//lines put their pixels in their layers, which must not be copied
		source.withdrawAllObjects();

		for(int i = 0 ; i < regions.size() ; i++) {

			int[] region = regions.get(i);
			if(skipEmpty && source.regionIsEmpty(region[0] , region[1] , region[2] , region[3])) {

				pieces.add(null);
				continue;

			}

			String name = uniqueArtboardName(baseName + " " + (i + 1));
			Artboard piece = Artboard.copyRegion(name , source , this , region[0] , region[1] , region[2] , region[3]);
			addLooseArtboardDontArrange(piece);
			pieces.add(piece);

		}

		source.showAllObjects();

		return pieces;

	}

	/**
	 * Deep copies the source artboard, naming the copy the given name.
	 * 
	 * @param source an existing artboard to make a deep copy of
	 * @param newArtboardName name of the copied artboard
	 * @return The result of the copy.
	 */
	@RenderThreadOnly public Artboard deepCopy(Artboard source , String newArtboardName) {
		
		Artboard result = Artboard.deepCopy(uniqueArtboardName(newArtboardName), source, this);
		addLooseArtboard(result); 
		return result;
		
	}

	/**
	 * Deep copies the source artboard, giving the result a default name.
	 * 
	 * @param source an existing artboard to make a deep copy of
	 * @return The result of the deep copy.
	 */
	@RenderThreadOnly public Artboard deepCopy(Artboard source) {
		
		return deepCopy(source , nextDefaultArtboardName());
		
	}
	
	/**
	 * Creates a new animation with the given name.
	 * 
	 * @param name name of this animation 
	 * @return The new Animation.
	 */
	public Animation createAnimation(String name) {
		
		Animation newAnimation = new Animation(name);
		addAnimation(newAnimation);
		return newAnimation;
		
	}
	
	/**
	 * Creates a new visual layer prototype from the given parameters and gives a new copy of it to each artboard.
	 * 
	 * @param name name of the visual layer prototype
	 * @return New visual layer prototype.
	 */
	public VisualLayerPrototype createVisualLayer(String name) {
		
		VisualLayerPrototype newVL = new VisualLayerPrototype(name);
		addVisualLayerPrototype(newVL);
		forEachNonShallowCopiedArtboard(artboard -> artboard.addVisualLayer(new VisualLayer(artboard , visualPalette() , newVL)));
		
		return newVL;
		
	}

	/**
	 * Adds the given artboard to this project. The artboard is understood to be loose, that is, to not be in any animations, but is not checked.
	 * 
	 * @param newArtboard artboard to add
	 * @throws NullPointerException if {@code newArtboard} is <code>null</code>.
	 */
	@RenderThreadOnly public void addLooseArtboard(Artboard newArtboard) {

		addLooseArtboardDontArrange(newArtboard);
		arrangeArtboards();
		
	}
	
	/**
	 * Adds the given artboard to this project in the given index. The artboard is understood to be loose, that is, to not be in any animations, but is
	 * not checked.
	 *  
	 * @param index index to place the artboard at
	 * @param artboard artboard to add
	 * @throws IndexOutOfBoundsException if {@code index} is invalid as an index for this project.
	 * @throws NullPointerException if {@code artboard} is <code>null</code>.
	 */
	@RenderThreadOnly public void addLooseArtboard(int index , Artboard artboard) {
		
		Objects.requireNonNull(artboard);
		
		synchronized(allArtboards) {
			
			allArtboards.add(index , artboard);
			artboardListVersion++;
			
		}
		
		synchronized(looseArtboards) {
			
			looseArtboards.add(artboard);
			
		}
		
		arrangeArtboards();
		
	}
	
	/**
	 * Adds the given artboard to this project. The artboard is understood to not be loose, meaning it is not in any animation.
	 * 
	 * @param add artboard to add
	 * @throws NullPointerException if {@code add} is <code>null</code>.
	 */
	@RenderThreadOnly public void addNonLooseArtboard(Artboard add) {
		
		Objects.requireNonNull(add);
		
		synchronized(allArtboards) {
			
			allArtboards.add(add);
			artboardListVersion++;
			
		}
		
		arrangeArtboards();
		
	}
	
	/**
	 * Adds the given artboard to this project. The artboard is understood to not be loose, meaning it is not in any animation.
	 * 
	 * @param index the index to add the artboard at
	 * @param add artboard to add
	 * @throws NullPointerException if {@code add} is <code>null</code>.
	 * @throws IndexOutOfBoundsException if {@code index} is invalid as an index.
	 */
	@RenderThreadOnly public void addNonLooseArtboard(int index , Artboard add) {
		
		Objects.requireNonNull(add);
		synchronized(allArtboards) {
			
			allArtboards.add(index , add);
			artboardListVersion++;
			
		}
		
		arrangeArtboards();
		
	}
	
	private void addLooseArtboardDontArrange(Artboard newArtboard) {

		Objects.requireNonNull(newArtboard);
		
		synchronized(allArtboards) {
			
			allArtboards.add(newArtboard);
			artboardListVersion++;
			
		}
		
		synchronized(looseArtboards) {
			
			looseArtboards.add(newArtboard);
		
		}

	}
	
	/**
	 * Adds the given visual layer prototype to this project's list of visual layer prototypes.
	 * 
	 * @param newVisualLayerPrototype visual layer prototype to add
	 */
	public void addVisualLayerPrototype(VisualLayerPrototype newVisualLayerPrototype) {
		
		visualLayerPrototypes.add(newVisualLayerPrototype);
	
	}
	
	/**
	 * Adds the given animation to this project's list of animations.
	 * 
	 * @param newAnimation animation to add
	 */
	public void addAnimation(Animation newAnimation) {
		
		animations.add(newAnimation);
		
	}
	
	void resizeIndexTextures() {
		
		forEachNonShallowCopiedArtboard(_ -> {});
		
	}

 	private Layer loadLayer(
 		Artboard artboard , 
 		String layerName , 
 		boolean hiding , 
 		boolean locked , 
 		boolean isCompressed , 
 		byte[] pixels
 	) {
		
		Layer layer = artboard.getLayer(layerName);
		ByteBuffer uncompressed;		
		byte[] pixelData = pixels;
				
		if(isCompressed) {
		
			ByteBuffer compressed = memAlloc(pixelData.length).put(pixelData).flip();
			uncompressed = layer.decode(compressed);
			memFree(compressed);
			
			
		} else uncompressed = memAlloc(pixelData.length).put(pixelData).flip();
		
		//do stuff with uncompressed
		//uncompressed is a buffer of ten byte regions containing x and y coordinates on the layer and lookup x and y to put there
		while(uncompressed.hasRemaining()) {
				
			layer.put(new LayerPixel(uncompressed.getInt() , uncompressed.getInt() , uncompressed.get() , uncompressed.get()));
				
		}
			
		memFree(uncompressed); 		
		layer.hiding(hiding);
		layer.setLock(locked);
		
		return layer;
	
	}

 	/**
 	 * Returns whether freemove mode is enabled.
 	 * 
 	 * @return {@code true} if freemove mode is enabled.
 	 */
 	public boolean freemoveMode() {
 		
 		return freemoveMode;
 		
 	}
 	
 	/**
 	 * Toggles on or off freemove mode.
 	 */
 	public void toggleFreemoveMode() {
 		
 		freemoveMode = !freemoveMode;

 	}

 	/**
 	 * Handles freemove mode.
 	 * 
 	 * @param cursorWorldCoords cursor world coordinates
 	 */
 	@RenderThreadOnly public void runFreemove(float[] cursorWorldCoords) {

 		if(paletteEditing) return;
 		if(freemoveMode && currentArtboard != null) freemoveArtboard(cursorWorldCoords);

 	}
 	
 	private void freemoveArtboard(float[] cursorWorldCoords) {

		cursorWorldCoords[0] = (int) Math.floor(cursorWorldCoords[0]);
		cursorWorldCoords[1] = (int) Math.floor(cursorWorldCoords[1]);
		
		if(isLoose(currentArtboard)) { 
		
			currentArtboard.moveTo((int)cursorWorldCoords[0], (int)cursorWorldCoords[1]);
			if(freemoveCheckCollisions) for(Artboard x : allArtboards) {
				
				if(x != currentArtboard && CollisionUtils.colliding(currentArtboard.positions, x.positions)) {
					
					int[] deltas = CollisionUtils.collisionDeltas(currentArtboard.positions , x.positions);
					resolveCollision(currentArtboard , deltas[0] , deltas[1]);

				}
				
			}
			
		} else for(Animation animation : animations) if(animation.hasArtboard(currentArtboard)) {
			
			int animationWidthDiv2 = (animation.frameWidth() * animation.numberFrames()) / 2;
			
			int animationMidX = (int) animation.getFrame(animation.numberFrames() - 1).board().rightX() - animationWidthDiv2;
			int animationMidY = (int) animation.getFrame(0).board().midY();
			
			int deltaX = (int) (cursorWorldCoords[0] - animationMidX);
			int deltaY = (int) (cursorWorldCoords[1] - animationMidY);
			
			animation.forAllArtboards(artboard -> artboard.translate(deltaX, deltaY));
			
			/*
			 * Resolves collisions between animations and other artboards by iterating over the boards of the animation and all 
			 * artboards not in the animation, resolving individual collisions between them, and then moving all artboards of the 
			 * animation accordingly.
			 */
			
			if(freemoveCheckCollisions) ResolveCollisions: for(var iter = animation.frames.iterator() ; iter.hasNext() ;) {
				
				Artboard artboard = iter.next().board;

				for(Artboard other : allArtboards) if(!animation.hasArtboard(other)) {
					
					if(CollisionUtils.colliding(artboard.positions, other.positions)) {

						int[] deltas = CollisionUtils.collisionDeltas(artboard.positions , other.positions);
						animation.forAllArtboards(moveArtboard -> resolveCollision(moveArtboard , deltas[0] , deltas[1]));
						continue ResolveCollisions;
						
					}
					
				}
				
			}
			
		}		
	
 	}

 	private void resolveCollision(Artboard x , int deltaX , int deltaY) {

		if(deltaX > deltaY) x.translate(deltaX , 0);
		else x.translate(0 , deltaY);
		
 	}
 	
 	/**
 	 * Returns whether {@code artboard} is a loose artboard.
 	 * 
 	 * @param artboard an artboard
 	 * @return {@code true} if {@code artboard} is loose.
 	 */
 	public boolean isLoose(Artboard artboard) {
 		
 		return looseArtboards.contains(artboard);
 		
 	}
 	
 	/**
 	 * Returns whether to check collisions during freemove mode.
 	 * 
 	 * @return {@code true} if collisions are being checked during freemove mode.
 	 */
 	public boolean freemoveCheckCollisions() {
 		
 		return freemoveCheckCollisions;
 		
 	}

 	/**
 	 * Toggles on or off collision checking during freemove mode.
 	 */
 	public void toggleFreemoveCheckCollisions() {
 		
 		freemoveCheckCollisions = !freemoveCheckCollisions;

 	}

	/**
	 * Invokes the given callback for each shape in this project. 
	 * 
	 * @param callback code to invoke
	 * @throws NullPointerException if {@code callback} is <code>null</code>.
	 */
	public void forAllShapes(Consumer<Shape> callback) {
		
		Objects.requireNonNull(callback);
		forEachNonShallowCopiedArtboard(artboard -> artboard.forAllLayers(layer -> layer.forEachShape(callback)));
		
	}
	
	/**
	 * Computes size and position data needed for exporting.
	 * 
	 * @return Record storing width, height, and midpoint information.
	 */
	public ProjectSizeAndPositions getProjectSizeAndPositions() {

		return sizeAndPositions(false);

	}

	/**
	 * Computes the size and position of exported images, which cover every artboard and every text note that is not hidden.
	 *
	 * @return Record storing width, height, and midpoint information.
	 */
	public ProjectSizeAndPositions getExportBounds() {

		return sizeAndPositions(true);

	}

	private ProjectSizeAndPositions sizeAndPositions(boolean includeTextNotes) {

		//gather information about the state of the objects being saved
		
		//world coordinates notating the extreme points of the project
		//the maximums start at the lowest value rather than 0, which would stretch the bounds to the origin when everything is left of or
		//below it
		float rightmostX = -Integer.MAX_VALUE , leftmostX = Integer.MAX_VALUE , uppermostY = -Integer.MAX_VALUE , lowermostY = Integer.MAX_VALUE;
		boolean found = false;

		//notes can be anywhere, including entirely left of or below every artboard
		if(includeTextNotes) for(TextNote x : textNotes) if(!x.hidden()) {

			found = true;
			rightmostX = Math.max(rightmostX , x.rightX());
			leftmostX = Math.min(leftmostX , x.leftX());
			uppermostY = Math.max(uppermostY , x.topY());
			lowermostY = Math.min(lowermostY , x.bottomY());

		}
		
	 	Iterator<Artboard> artboards = allArtboards();
		
	 	while(artboards.hasNext()) {
			
			Artboard x = artboards.next();
			found = true;

			//dont use else if's here because if there is only one artboard, we wont set all values, which we need to do.
			if(x.rightX() > rightmostX) rightmostX = x.rightX();
			if(x.leftX() < leftmostX) leftmostX = x.leftX();
			if(x.topY() > uppermostY) uppermostY = x.topY();
			if(x.bottomY() < lowermostY) lowermostY = x.bottomY();
			
		}
		
		//an empty project has no bounds
		if(!found) return new ProjectSizeAndPositions(0 , 0 , 0 , 0 , 0 , 0 , 0 , 0);

		float
			width = rightmostX - leftmostX ,
			height = uppermostY - lowermostY ,				
			midpointX = rightmostX - (width / 2) ,
			midpointY = uppermostY - (height / 2);
		
		return new ProjectSizeAndPositions(leftmostX , rightmostX , lowermostY , uppermostY , width , height , midpointX , midpointY);
		
	}

 	private ArtboardPalette loadPalette(PaletteChunk chunk) {

 		int width = chunk.width();
 		int height = chunk.height();
 		byte[] pixelData = chunk.pixelData();
 		
 		ArtboardPalette palette = new ArtboardPalette(chunk.channels() , width , height);
 		palette.initialize();
 		palette.resizeAndCopy(width , height);
 		
 		//this skips the first two entries, the background pixel values
 		int i = 2 * chunk.channels();
 		
 		byte[] channelValues = new byte[chunk.channels()];
 		while(i < pixelData.length) {
 			
 			for(int j = 0 ; j < chunk.channels() ; j++) channelValues[j] = pixelData[i++];
 			palette.put(palette.new PalettePixel(channelValues));
 			
 		}
 		
 		return palette;
 		
 	}
 	
 	private Artboard loadArtboard(ArtboardChunk chunk) {
 		
 		Artboard newArtboard = createArtboardDontArrange(chunk.name() , chunk.width() , chunk.height() , true);
 		 		
 		//also set up visual layer ranks here. the order the chunks are found are the ranks the layers are supposed to be in
 		int i = 0;
 		for(VisualLayerDataChunk x : chunk.visualLayers()) { 
 			
 			VisualLayer layer = (VisualLayer) loadLayer(newArtboard , x);
 			int previousRank = newArtboard.getLayerRank(layer);
 			if(previousRank != i) newArtboard.moveVisualLayerRank(previousRank , i);
 			i++;

 		}
 		
 		//nonvisual layers of files before NVQ are dropped, so an artboard that had one active starts on its first visual layer
 		newArtboard.setActiveLayer(newArtboard.getVisualLayer(chunk.isActiveLayerVisual() ? chunk.activeLayerIndex() : 0));
 		newArtboard.showAllNonHiddenVisualLayers();

 		return newArtboard;

 	}

 	private Layer loadLayer(Artboard artboard , VisualLayerDataChunk chunk) {
 		
 		return loadLayer(artboard , chunk.name() , chunk.hiding() , chunk.locked() , chunk.isCompressed() , chunk.pixelData());
 		
 	}

 	private void loadAnimation(AnimationChunk x , boolean zeroTimeFramesAreOff) {

 		Animation animation = createAnimation(x.name());
 		float defaultTime = loadedFrameTime(x.defaultSwapType() , x.defaultSwapTime() , x.defaultUpdates() , zeroTimeFramesAreOff);
 		animation.setTime(defaultTime);

 		currentAnimation(animation);

 		for(AnimationFrameChunk y : x.frames()) {

 			appendArtboardToCurrentAnimationDontArrange(getArtboard(y.artboardName()));
 			//most recent frame
 			AnimationFrame frame = animation.getFrame(animation.numberFrames() - 1);
 			float time = loadedFrameTime(y.swapType() , y.frameTime() , y.frameUpdates() , zeroTimeFramesAreOff);
 			if(time == defaultTime) frame.time(animation.defaultSwapTime());
 			else frame.time(new FloatReference(time));

 		}

 	}

 	/**
 	 * Returns the milliseconds a saved frame lasts. Frames are only timed in milliseconds now, and 0 milliseconds turns a frame off. Older
 	 * files could also time frames in updates, and their 0 millisecond frames showed for one update; both are converted at 60 updates a
 	 * second, as one update at least.
 	 */
 	private static float loadedFrameTime(String swapType , float millis , int updates , boolean zeroTimeFramesAreOff) {

 		if(zeroTimeFramesAreOff) return millis;
 		if(AnimationSwapType.SWAP_BY_UPDATES.name().equals(swapType)) return Math.round(Math.max(updates , 1) * 1000f / 60f);
 		return millis == 0 ? Math.round(1000f / 60f) : millis;

 	}

	private void loadTextNote(TextNoteChunk chunk) {

		TextSettings settings = chunk.settings();

		//the font may have been removed from assets/fonts since the project was saved
		if(!TextRasterizer.THE_RASTERIZER.hasFont(settings.font())) {

			List<String> fonts = TextRasterizer.THE_RASTERIZER.fontNames();
			if(fonts.isEmpty()) {

				Logging.syserrln("No fonts are available, so the text note \"" + settings.text() + "\" was not loaded.");
				return;

			}

			Logging.syserrln("Font " + settings.font() + " is missing, using " + fonts.get(0) + " for \"" + settings.text() + "\".");
			settings = settings.withFont(fonts.get(0));

		}

		try {

			TextNote note = new TextNote(settings , chunk.leftX() , chunk.bottomY() , channelsPerPixel);
			note.hidden(chunk.hidden());
			textNotes.add(note);

		} catch(IllegalArgumentException e) {

			Logging.syserrln("The text note \"" + settings.text() + "\" covers no pixels and was not loaded.");

		}

	}

	private void loadBezierLines(ArtboardShapesAndLinesChunk x, Artboard artboard) {
		
		BezierChunk[] beziers = x.bezierLines();
		for(BezierChunk bezier : beziers) {
			
			LineChunk line = bezier.line();
			int layerIndex = line.layerIndex();
			//objects of nonvisual layers from before NVQ are dropped with their layers; their palette cells are skipped too
			if(!line.belongsToVisualLayer()) {

				droppedObjectCells.computeIfAbsent(artboard , _ -> new int[4])[3] += 1;
				continue;

			}

			Layer owner = artboard.getVisualLayer(layerIndex);
			//curves are saved with the bezier lines, told apart by their kind
			PointLine loaded = bezier.iterations() == CTSP2File.CURVE_KIND ? owner.newCurveLine(line.color()) : owner.newBezierLine(line.color());
			loaded.setEndpoint1(artboard, line.endpoint1X(), line.endpoint1Y());
			loaded.setEndpoint2(artboard, line.endpoint2X(), line.endpoint2Y());
			loaded.thickness(line.thickness()); 				
			for(Vector2f p : bezier.controlPoints()) loaded.controlPoint(artboard, (int)p.x, (int)p.y);
			
		}
		
	}

	private void loadLinearLines(ArtboardShapesAndLinesChunk x, Artboard artboard) {
		
		LinearChunk[] linears = x.linearLines();
		for(LinearChunk linear : linears) {
			
			LineChunk line = linear.line();
			int layerIndex = line.layerIndex();
			//objects of nonvisual layers from before NVQ are dropped with their layers; their palette cells are skipped too
			if(!line.belongsToVisualLayer()) {

				droppedObjectCells.computeIfAbsent(artboard , _ -> new int[4])[2] += 1;
				continue;

			}

			Layer owner = artboard.getVisualLayer(layerIndex);
			LinearLine loaded = owner.newLinearLine(line.color());
			loaded.setEndpoint1(artboard, line.endpoint1X(), line.endpoint1Y());
			loaded.setEndpoint2(artboard, line.endpoint2X(), line.endpoint2Y());
			loaded.thickness(line.thickness());
			
		}
		
	}

	private void loadRectangles(ArtboardShapesAndLinesChunk x, Artboard artboard) {
		
		RectangleChunk[] rectangles = x.rectangles();
		for(RectangleChunk rectangle : rectangles) {
			
			ShapeChunk shape = rectangle.shape();
			int layerIndex = shape.layerIndex();
			//objects of nonvisual layers from before NVQ are dropped with their layers; their palette cells are skipped too
			if(!shape.belongsToVisualLayer()) {

				droppedObjectCells.computeIfAbsent(artboard , _ -> new int[4])[1] += 2;
				continue;

			}

			Layer owner = artboard.getVisualLayer(layerIndex);
			Rectangle loaded = owner.newRectangle(
				artboard, 
				shape.width(), 
				shape.height(), 
				shape.borderColor(), 
				shape.fillColor(), 
				shape.fill(), 
				false
			);
			
			loaded.hide(shape.hide());
			placeLoadedShape(artboard , loaded , shape.offsetX() , shape.offsetY());
			
		}
		
	}

	private void loadEllipses(ArtboardShapesAndLinesChunk x, Artboard artboard) {
		
		EllipseChunk[] ellipses = x.ellipses();
		for(EllipseChunk ellipse : ellipses) {
			
			ShapeChunk shape = ellipse.shape();
			int layerIndex = shape.layerIndex();
			//objects of nonvisual layers from before NVQ are dropped with their layers; their palette cells are skipped too
			if(!shape.belongsToVisualLayer()) {

				droppedObjectCells.computeIfAbsent(artboard , _ -> new int[4])[0] += 2;
				continue;

			}

			Layer owner = artboard.getVisualLayer(layerIndex);
			/*
			 * Ellipses saved before they were drawn into layers were drawn one pixel wider and taller than their saved size, their radius
			 * out from the middle in each direction. Those files have a positive iteration count; newer ones save the exact box.
			 */
			boolean exactBox = ellipse.iterations() == CTSP2File.EXACT_ELLIPSE_BOX;
			Ellipse loaded = owner.newEllipse(
				artboard , 
				exactBox ? shape.width() : 2 * ellipse.xRadius() + 1 , 
				exactBox ? shape.height() : 2 * ellipse.yRadius() + 1 , 
				shape.borderColor() , 
				shape.fillColor() ,  
				shape.fill(), 
				false
			);
			
			loaded.hide(shape.hide());				
			placeLoadedShape(artboard , loaded , shape.offsetX() , shape.offsetY());
			
		}
		
	}

	/*
	 * Moves a loaded shape so its middle is the saved offset from the middle of its artboard. Shapes are drawn when the project shows its
	 * artboards' shapes and lines after loading.
	 */
	private void placeLoadedShape(Artboard artboard , Shape shape , float offsetX , float offsetY) {

		shape.position(
			Math.round(artboard.width() / 2f + offsetX - shape.shapeWidth() / 2f) ,
			Math.round(artboard.height() / 2f + offsetY - shape.shapeHeight() / 2f)
		);

	}
	
	/**
	 * Moves the camera to the source artboard of {@code copy}, a shallow copied artboard.
	 * 
	 * @param copy artboard whose source is being moved to
	 * @throws NullPointerException if {@code copy} is <code>null</code>.
	 * @throws IllegalArgumentException if {@code copy} is not a shallow copy.
	 */
	public void moveCameraToSourceOf(Artboard copy) {

		moveCameraTo(getSource(copy));

	}

	/**
	 * Moves the camera so it is centered on {@code artboard}.
	 *
	 * @param artboard an artboard of this project
	 * @throws NullPointerException if {@code artboard} is <code>null</code>.
	 */
	public void moveCameraTo(Artboard artboard) {

		Matrix4f cameraTranslation = engine.camera().viewTranslation();
		Vector3f translationBuffer = new Vector3f();
		cameraTranslation.getTranslation(translationBuffer);
		cameraTranslation.translate(translationBuffer.negate().sub(artboard.midX() , artboard.midY() , 0));

	}
	
	public void registerSourceAndShallowCopies(Artboard source , List<Artboard> shallowCopies) {
		
		copier.registerCopySourceAndShallowCopies(source , shallowCopies);
		
	}
	
	/**
	 * Adds a tile set.
	 *
	 * @param index the index to put it at
	 * @param set a tile set
	 */
	public void addTileSet(int index , TileSet set) {

		tilesets.add(index , set);

	}

	/**
	 * Removes a tile set. If it was current, the one that takes its place or the one before it becomes current.
	 *
	 * @param set a tile set of this project
	 * @return The index it had.
	 */
	public int removeTileSet(TileSet set) {

		int index = tilesets.indexOf(set);
		tilesets.remove(index);
		if(currentTileSet == set) currentTileSet = tilesets.isEmpty() ? null : tilesets.get(Math.min(index , tilesets.size() - 1));
		return index;

	}

	/**
	 * Returns the tile sets of this project.
	 *
	 * @return The tile sets.
	 */
	public List<TileSet> getTileSets() {

		return tilesets;

	}

	/**
	 * Returns the number of tile sets of this project.
	 *
	 * @return Number of tile sets.
	 */
	public int numberTileSets() {

		return tilesets.size();

	}

	/**
	 * Returns the current tile set.
	 *
	 * @return The current tile set, or {@code null}.
	 */
	public TileSet currentTileSet() {

		return currentTileSet;

	}

	/**
	 * Sets the current tile set.
	 *
	 * @param set a tile set of this project, or {@code null}
	 */
	public void currentTileSet(TileSet set) {

		currentTileSet = set;

	}

	/**
	 * Returns whether a tile set may be given a name, which must not be blank or the name of another tile set.
	 *
	 * @param set the tile set being named, or {@code null} for a new one
	 * @param name a name
	 * @return Whether the name can be used.
	 */
	public boolean canNameTileSet(TileSet set , String name) {

		if(name.isBlank()) return false;

		for(int i = 0 ; i < tilesets.size() ; i++) if(tilesets.get(i) != set && tilesets.get(i).name().equals(name)) return false;
		return true;

	}

	/**
	 * Renames a tile set.
	 *
	 * @param set a tile set of this project
	 * @param name its new name
	 */
	public void renameTileSet(TileSet set , String name) {

		set.setName(name);

	}

	/**
	 * Returns whether an artboard is a tile of any tile set.
	 *
	 * @param artboard an artboard, which isn't a shallow copy
	 * @return Whether {@code artboard} is a tile.
	 */
	public boolean isTile(Artboard artboard) {

		for(int i = 0 ; i < tilesets.size() ; i++) if(tilesets.get(i).contains(artboard)) return true;
		return false;

	}

	/**
	 * Returns the tile sets loaded from {@code .ctst} files, which levels are built from.
	 *
	 * @return The tile library.
	 */
	public TileLibrary tileLibrary() {

		return tileLibrary;

	}

	/**
	 * Returns the artboard that holds the level of {@code artboard}: the artboard itself, or the source of a shallow copy, since copies
	 * share their source's layers.
	 *
	 * @param artboard an artboard
	 * @return The artboard whose {@link Artboard#levelMap()} applies.
	 */
	public Artboard levelArtboard(Artboard artboard) {

		return copier.isCopy(artboard) ? copier.getSourceOf(artboard) : artboard;

	}

	/**
	 * Adds a placed tile to its layer and draws it, on top of what is there.
	 *
	 * @param placement a placement that isn't in its layer
	 */
	@RenderThreadOnly public void addTilePlacement(TilePlacement placement) {

		Layer layer = placement.layer();
		layer.insertPlacement(layer.numberPlacements() , placement);
		placement.reset(placement.target() , layer);

	}

	/**
	 * Takes a placed tile out of its layer. Placements above it that overlap it, directly or through each other, are taken out first and
	 * drawn again after, so what each one keeps of the pixels beneath it stays right.
	 *
	 * @param placement a placement in its layer
	 */
	@RenderThreadOnly public void removeTilePlacement(TilePlacement placement) {

		Layer layer = placement.layer();
		int index = layer.indexOfPlacement(placement);
		ArrayList<TilePlacement> lifted = liftedPlacements;
		lifted.clear();
		lifted.add(placement);
		for(int i = index + 1 , number = layer.numberPlacements() ; i < number ; i++) {

			TilePlacement above = layer.placement(i);
			for(int j = 0 ; j < lifted.size() ; j++) if(above.overlaps(lifted.get(j))) {

				lifted.add(above);
				break;

			}

		}

		for(int i = lifted.size() - 1 ; i >= 0 ; i--) {

			TilePlacement x = lifted.get(i);
			x.withdraw(x.target() , layer);
			x.forget();

		}

		layer.removePlacement(placement);
		for(int i = 1 ; i < lifted.size() ; i++) lifted.get(i).reset(lifted.get(i).target() , layer);
		lifted.clear();

	}

	/**
	 * Makes an empty level on an artboard.
	 *
	 * @param artboard an artboard with no level, which isn't a shallow copy
	 * @return The level.
	 */
	@RenderThreadOnly public LevelMap makeLevel(Artboard artboard) {

		LevelMap level = new LevelMap(this , artboard , artboard.name.hashCode() * 0x9E3779B97F4A7C15L ^ System.nanoTime());
		artboard.levelMap(level);
		return level;

	}

	/**
	 * Returns whether any artboard's level uses a loaded tile set.
	 *
	 * @param set a loaded set
	 * @return Whether a layer of a level has it attached.
	 */
	public boolean levelsUse(LoadedTileSet set) {

		boolean[] used = {false};
		forEachNonShallowCopiedArtboard(artboard -> {

			LevelMap level = artboard.levelMap();
			if(level == null || used[0]) return;
			for(TileLayer layer : level.map().layers()) if(layer.slotOf(set) >= 0) used[0] = true;

		});

		return used[0];

	}

	/**
	 * Records the tile sets {@code artboard} is a tile of, to give to {@link #restoreTileUse} when undoing its removal.
	 *
	 * @param artboard an artboard about to be removed
	 * @return What it is used for.
	 */
	public TileUseBackup backupTileUse(Artboard artboard) {

		TileUseBackup backup = new TileUseBackup();
		for(int i = 0 ; i < tilesets.size() ; i++) {

			TileSet set = tilesets.get(i);
			if(set.contains(artboard)) backup.sets.add(new TileUseBackup.SetBackup(set , set.snapshot()));

		}

		return backup;

	}

	/**
	 * Puts an artboard back in the tile sets it was a tile of, after undoing its removal.
	 *
	 * @param artboard the artboard
	 * @param backup what {@link #backupTileUse} gave before the removal
	 */
	@RenderThreadOnly public void restoreTileUse(Artboard artboard , TileUseBackup backup) {

		for(TileUseBackup.SetBackup x : backup.sets) x.set().restore(x.snapshot());

	}

	/**
	 * Takes {@code artboard} out of the tile sets it is a tile of, because it is leaving the project.
	 */
	private void forgetTileUse(Artboard artboard) {

		if(artboard.isShallowCopy()) return;

		for(int i = 0 ; i < tilesets.size() ; i++) {

			TileSet set = tilesets.get(i);
			for(int j = set.numberTiles() - 1 ; j >= 0 ; j--) if(set.tile(j).board() == artboard) {

				EnvironmentTile tile = set.tile(j);
				set.removeTile(tile);
				set.withoutTile(tile.id());

			}

		}

	}

	/**
	 * Adds the tile data of a loaded file: the loaded tile sets, the sets authored from artboards, and the levels, which draw their tiles.
	 * Placed tiles of files from before levels are drawn once from the artboards they showed and left as paint. Names that no longer
	 * resolve are skipped. Runs once the objects of every artboard are drawn.
	 */
	@RenderThreadOnly private void loadTileData(CTSP3File ctsp3) {

		for(TileLibrary.Source source : ctsp3.tileLibrary()) {

			try {

				TileLibrary.Entry entry = tileLibrary.load(this , source);
				for(String problem : entry.problems()) Logging.syserrln(entry.loaded().set().setId() + ": " + problem);

			} catch(RuntimeException e) {

				Logging.syserrln("A tile set from " + source.sourcePath() + " couldn't be loaded: " + e.getMessage());

			}

		}

		for(CTSP3File.TileSetChunk chunk : ctsp3.tileSets()) {

			TileSet set = new TileSet(chunk.name());
			set.nextTileId(chunk.nextTileId());
			set.groups(chunk.groups());
			set.terrains(chunk.terrains());
			EnvironmentTile selected = null;
			for(int i = 0 ; i < chunk.tiles().length ; i++) {

				Artboard artboard = loadedArtboardNamed(chunk.tiles()[i]);
				if(artboard == null) {

					Logging.syserrln("Tile set " + chunk.name() + " refers to missing artboard " + chunk.tiles()[i]);
					if(chunk.tileIds()[i] != 0) set.withoutTile(chunk.tileIds()[i]);
					continue;

				}

				EnvironmentTile tile = new EnvironmentTile(artboard , chunk.tileIds()[i]);
				set.addTile(tile);
				if(i == chunk.selected()) selected = tile;

			}

			if(selected != null) set.selectedTile(selected);
			set.exported(chunk.exportSetId() , chunk.exportFolder() , chunk.exportRevision() , chunk.exportIndexed());
			tilesets.add(set);

		}

		if(!tilesets.isEmpty()) currentTileSet = tilesets.get(0);

		for(CTSP3File.TilePlacementChunk chunk : ctsp3.tilePlacements()) {

			Artboard target = loadedArtboardNamed(chunk.target()) , source = loadedArtboardNamed(chunk.source());
			VisualLayer layer = target == null ? null : target.getVisualLayer(chunk.layer());
			if(layer == null || source == null) {

				Logging.syserrln("A placed tile refers to missing artboard or layer " + chunk.target() + " , " + chunk.layer() + " , " + chunk.source());
				continue;

			}

			TilePlacement placement = new TilePlacement(new TilePixels.OfArtboard(source) , target , layer , chunk.leftX() , chunk.bottomY());
			addTilePlacement(placement);
			layer.removePlacement(placement);
			placement.detached(true);

		}

		for(CTSP3File.LevelChunk chunk : ctsp3.levels()) {

			Artboard artboard = loadedArtboardNamed(chunk.artboard());
			if(artboard == null) Logging.syserrln("A level refers to missing artboard " + chunk.artboard());
			else artboard.levelMap(LevelMap.load(this , artboard , chunk.level()));

		}

	}

	/**
	 * Returns the artboard with the given name, or {@code null}. Shallow copies share their source's name, so this gives the source.
	 */
	private Artboard loadedArtboardNamed(String name) {

		synchronized(allArtboards) {

			for(Artboard x : allArtboards) if(x.name.equals(name)) return copier.isCopy(x) ? copier.getSourceOf(x) : x;

		}

		return null;

	}
	
 	@RenderThreadOnly @Override public void shutDown() {

 		if(isFreed()) return;
 		
		forEachArtboard(Artboard::shutDown);
		if(paletteSet != null) paletteSet.shutDown();
		nonVisualSchema.layerTypes().forEach(NonVisualLayerPrototype::shutDown);
		deletedLayerTypes.forEach(NonVisualLayerPrototype::shutDown);
		textNotes.forEach(TextNote::shutDown);
		tilesets.clear();
		currentTileSet = null;
		tileLibrary.shutDown();
		liftedPlacements.clear();
		isFreed.set(true);
		
	}
	
	@Override public boolean isFreed() {

		return isFreed.get();
		
	}
 	
}