/**
 * Copyright 2025, All Rights Reserved.
 * ————————————————————————————————————
 * This file and any accompanying files
 * belong to STEEL Softworks, LLC. Do 
 * not distribute these files without 
 * permission from Chris Brown, owner 
 * of STEEL Softworks, at 
 * chris@steelsoftworks.net
 * ————————————————————————————————————
 */
package cs.csss.editor;

import static cs.csss.editor.event.CSSSMemoryEvent.SHUTDOWN_ON_REMOVE_FROM_REDO;
import static cs.csss.editor.event.CSSSMemoryEvent.SHUTDOWN_ON_REMOVE_FROM_UNDO;

import java.io.File;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkPluginFilter;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.brush.Add_FrameBrush;
import cs.csss.editor.brush.CSSSBrush;
import cs.csss.editor.brush.CSSSModifyingBrush;
import cs.csss.editor.brush.EraserBrush;
import cs.csss.editor.brush.Eye_DropperBrush;
import cs.csss.editor.brush.Flood_FillBrush;
import cs.csss.editor.brush.LinesBrush;
import cs.csss.editor.brush.PencilBrush;
import cs.csss.editor.brush.Replace_AllBrush;
import cs.csss.editor.brush.Select_AreaBrush;
import cs.csss.editor.brush.Select_ArtboardBrush;
import cs.csss.editor.brush.Select_SelectorBrush;
import cs.csss.editor.brush.Set_OriginBrush;
import cs.csss.editor.brush.ShapesBrush;
import cs.csss.editor.brush.SubregionBrush;
import cs.csss.editor.brush.Tiles_Brush;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.CSSSMemoryEvent;
import cs.csss.editor.event.DetachShapeEvent;
import cs.csss.editor.event.ImportToPaletteEvent;
import cs.csss.editor.event.ScriptEvent;
import cs.csss.editor.event.SetActiveColorEvent;
import cs.csss.editor.event.ShutDownEventEvent;
import cs.csss.editor.line.Line;
import cs.csss.editor.line.PointLine;
import cs.csss.editor.palette.AnalogousPalette;
import cs.csss.editor.palette.ComplementaryPalette;
import cs.csss.editor.palette.MonochromaticPalette;
import cs.csss.editor.shape.Ellipse;
import cs.csss.editor.shape.Rectangle;
import cs.csss.editor.shape.Shape;
import cs.csss.editor.ui.AnimationPanel;
import cs.csss.editor.ui.PanelSlot;
import cs.csss.editor.ui.FilePanel;
import cs.csss.editor.ui.LHSPanel;
import cs.csss.editor.ui.RHSPanel;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Control;
import cs.csss.engine.Engine;
import cs.csss.engine.Logging;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.Pixel;
import cs.csss.engine.UITheme;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.IndexPixel;
import cs.csss.project.LayerPixel;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.PaletteArtboard;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;
import cs.csss.project.TextNote;
import cs.csss.project.TileSet;
import cs.csss.project.VisualLayer;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.TagTypeDefinition;
import net.ss.tiles.TileGroup;
import net.steelsoftworks.nvq.PayloadKind;
import sc.core.SCDisplay;
import sc.core.SCGLFWWindow;
import sc.core.SCShutDown;
import sc.core.graphics.SCOrthographicCamera;
import sc.core.graphics.nanovg.SCNanoVGFrame;
import sc.core.ui.SCElements.SCUI;
import sc.core.ui.SCNuklear;

/**
 * Editor handles tasks relating to modifying artboards. It functions on a largely event-driven architecture where implementations of 
 * {@link cs.csss.editor.brush.CSSSBrush CSSSBrush} emit events which this class will receive and invoke. 
 * 
 * @author Chris Brown
 *
 */
public class Editor implements SCShutDown {
		
	static final int DEFAULT_UNDO_REDO_STACK_SIZE = 1024;
		
	//create the brushes used by all editors
	public static final Select_ArtboardBrush theArtboardSelector = new Select_ArtboardBrush();
	public static final PencilBrush thePencilBrush = new PencilBrush();
	public static final EraserBrush theEraserBrush = new EraserBrush();
	public static final Eye_DropperBrush theEyeDropper = new Eye_DropperBrush();
	public static final Flood_FillBrush theFloodFill = new Flood_FillBrush();
	public static final Replace_AllBrush theReplaceAllBrush = new Replace_AllBrush();
	public static final Select_AreaBrush theSelectAreaBrush = new Select_AreaBrush();
	public static final Add_FrameBrush theAddFrameBrush = new Add_FrameBrush();
	public static final Tiles_Brush theTilesBrush = new Tiles_Brush();
	public static final Select_SelectorBrush theSelectSelectorBrush = new Select_SelectorBrush();
	public static final SubregionBrush theSubregionBrush = new SubregionBrush();
	public static final Set_OriginBrush theSetOriginBrush = new Set_OriginBrush();
	private static volatile CSSSBrush theScriptBrush = null;
	private static ShapesBrush theShapeBrush;
	private static LinesBrush theLineBrush;

	/**
	 * Returns the brush made by the chosen brush script, a {@link CSSSModifyingBrush} if the script wants a radius.
	 *
	 * @return The script brush, or {@code null} if no brush script was chosen.
	 */
	public static CSSSBrush theScriptBrush() {

		return theScriptBrush;

	}

	/**
	 * Returns the shape brush.
	 * 
	 * @return Shape brush.
	 */
	public static ShapesBrush theShapeBrush() {
		
		return theShapeBrush;
		
	}
	
	/**
	 * Returns the line brush. 
	 *  
	 * @return Line brush.
	 */
	public static LinesBrush theLineBrush() {
		
		return theLineBrush;
		
	}
	
	public final IntConsumer setCameraMoveRate;
	public final IntSupplier getCameraMoveRate;
	
	private final Engine engine;
	private final JythonScriptExecutor jython = new JythonScriptExecutor();
		
	private volatile CSSSBrush currentBrush = thePencilBrush;
	//the brush to go back to once the animation panel, which only allows the add frame brush, closes
	//the brush to go back to when the animation panel or tile set panel closes
	private CSSSBrush brushBeforePanel = thePencilBrush;

	//the break apart menu while one of its groups selects by brush, and the brush to go back to when none does
	private volatile BreakApartBrushTarget breakApartBrushTarget = null;
	private CSSSBrush brushBeforeBreakApart = thePencilBrush;

	private ConcurrentLinkedDeque<CSSSEvent> events = new ConcurrentLinkedDeque<>();
	private UndoRedoStack 
		redos = new UndoRedoStack(DEFAULT_UNDO_REDO_STACK_SIZE) , 
		undos = new UndoRedoStack(DEFAULT_UNDO_REDO_STACK_SIZE);
	
	//the space the animation panel and the two tile panels share, with its draggable top edge
	private final PanelSlot panelSlot;
	private final AnimationPanel animationPanel;
	private final ArtboardTileThumbnails tileThumbnails = new ArtboardTileThumbnails();
	//the terrain editor's own thumbnails, since its set needn't be the Tile Set Editor's current one, which that panel's thumbnails follow
	private final ArtboardTileThumbnails terrainThumbnails = new ArtboardTileThumbnails();
	private volatile TileSet terrainThumbnailSet = null;
	//authoring tile sets from artboards
	private final TileSetEditorPanel tileSetPanel;
	//building levels from loaded tile sets
	private final LevelTiles levelTiles;
	private final Runnable followLevelTiles;
	private final LHSPanel leftSidePanel;
	private final RHSPanel rightSidePanel;
	
	private ChannelBuffer currentColor = new ChannelBuffer();
	//colors recently drawn with, and the project they belong to, since they're cleared when the project changes
	private final AutoPalette recentColors = new AutoPalette();
	private CSSSProject recentColorsProject;
	//file name of the script the script brush was last made from, or null
	private volatile String scriptBrushFileName;
	//set on the render thread when the script brush raised, so the main thread can put the pencil back
	private volatile boolean scriptBrushFailed = false;

	private final RegionClipboard clipboard = new RegionClipboard();

	private final BreakApartRender breakApartRender = new BreakApartRender();

	private final TextNotePlacer textNotePlacer = new TextNotePlacer();
	
	private boolean colorInputsAreHex = false;
	
	//NanoVG rectangle used to approximately show where the user will modify with their next action if they are using a modification 
	//brush of some kind.
	private final SelectionAreaBounder modifyingBounder = new SelectionAreaBounder();
	
	/*
	 * Whether brushes draw with a cell of the palette, picked from the painter's palette, rather than the color picker's color. The last
	 * one picked wins. Cells are only drawn with in visual layers, and never in the palette editor, which edits colors.
	 */
	private volatile boolean referencingPaletteDirectly = false;
	private volatile LookupPixel currentColorIndices;
	//the cells most recently picked, newest first, as y * 256 + x
	private static final int RECENT_CELLS = 8;
	private final int[] recentCells = new int[RECENT_CELLS];
	private volatile int numberRecentCells = 0;
	//the project the recent cells belong to, since they're cleared when it changes
	private CSSSProject recentCellsProject;

	//the camera before the palette editor opened, and the camera of the palette editor the last time it closed
	private final Matrix4f viewBeforePaletteEditor = new Matrix4f() , paletteEditorView = new Matrix4f();
	private float zoomBeforePaletteEditor = 1f , paletteEditorZoom = 1f;
	private boolean paletteEditorViewSaved = false;
	//where the canvas was when the palette editor's view was saved
	private float paletteEditorCanvasX , paletteEditorCanvasY;
	//whether pixels copied from an artboard into the palette are pointed at the cells they were copied into
	private volatile boolean remapImports = true;
	private CSSSProject paletteEditorViewProject;

	//the subregion whose row a panel has hovered this frame, and the one being outlined
	private volatile Subregion hoveredSubregion , outlinedSubregion;
	private final Consumer<SCNanoVGFrame> drawSubregions = this::drawSubregions;
	private final Consumer<SCNanoVGFrame> drawOrigin = this::drawOrigin;
	//NVQ previews: the document they query and what they draw
	private final NVQPreview nvqPreview = new NVQPreview(this);
	private final NVQOverlay nvqOverlay = new NVQOverlay();
	//counts events done, undone and redone, so previews know when the project may have changed
	private volatile long editVersion = 0;
	private volatile boolean originShownThisFrame = false;
	private final float[] originScreenToWorld = new float[2];
	private final int[] cursorPixel = new int[2];
	
	private ConcurrentLinkedDeque<Consumer<SCNanoVGFrame>> nanoVGRenderCallbacks = new ConcurrentLinkedDeque<>();

	private Shape activeShape = null;
	private Line activeLine = null;
	
	private ActiveItemBounder activeShapeBounder = new ActiveItemBounder();	
	private ActiveItemBounder activeLineBounder = new ActiveItemBounder();

	//the shape or line whose row the RHS panel has hovered this frame and its artboard, and the pair being outlined on the canvas
	private volatile LiveObject hoveredObject , outlinedObject;
	private volatile Artboard hoveredObjectArtboard , outlinedObjectArtboard;
	private final Consumer<SCNanoVGFrame> outlineHoveredObject = this::outlineHoveredObject;
	//a shape or line picked on the canvas, whose row the RHS panel scrolls to
	private volatile LiveObject objectToReveal;

	//panning with the camera control: the cursor's screen position when the camera last followed it, and a reused buffer to read it into
	private final SCGLFWWindow<Integer> window;
	private final double[] panCursor = new double[2];
	private double panFromX , panFromY;
	private final float[] panWorldTo = new float[2] , panWorldFrom = new float[2];
	private boolean panning = false;
	
	/**
	 * Creates an editor object. 
	 * 
	 * @param engine the engine of this application
	 * @param display display for the application
	 */
	public Editor(Engine engine , SCDisplay<Integer> display) {

		this(engine , display , true);

	}

	/**
	 * Creates an editor without panels, for Sprite Studio's command line mode, which has no UI. Only the editor's events, undo and redo,
	 * scripts and current color are used then, and {@link #update()} is never called.
	 *
	 * @param engine the engine of this application
	 * @param display display for the application, whose window is hidden and which has no Nuklear
	 * @return The editor.
	 */
	public static Editor headless(Engine engine , SCDisplay<Integer> display) {

		return new Editor(engine , display , false);

	}

	private Editor(Engine engine , SCDisplay<Integer> display , boolean withPanels) {

		this.engine = engine;
		window = display.window();

		setCameraMoveRate = engine::cameraMoveRate;
		getCameraMoveRate = engine::cameraMoveRate;

		if(withPanels) {

			SCNuklear nuklear = display.nuklear();
			leftSidePanel = new LHSPanel(this , nuklear , engine.nanoVG());
			new FilePanel(this , nuklear);
			rightSidePanel = new RHSPanel(this , nuklear);
			//the animation panel, the Tile Set Editor and Level Tiles take turns in one space, whose top edge the user can drag
			panelSlot = new PanelSlot(leftSidePanel , rightSidePanel , nuklear , engine.nanoVG());
			animationPanel = new AnimationPanel(this , nuklear , panelSlot);

			tileSetPanel = new TileSetEditorPanel(
				this ,
				nuklear ,
				tileThumbnails ,
				panelSlot::leftX ,
				panelSlot::topY ,
				panelSlot::width ,
				panelSlot::height
			);

			panelSlot.attach(tileSetPanel.ui());

			levelTiles = new LevelTiles(
				this ,
				engine ,
				nuklear ,
				panelSlot::leftX ,
				panelSlot::topY ,
				panelSlot::width ,
				panelSlot::height
			);

			panelSlot.attach(levelTiles.panel().ui());

			followLevelTiles = () -> levelTiles.follow(currentArtboard());

		} else {

			//the command line mode has no UI, so it has no panels
			leftSidePanel = null;
			rightSidePanel = null;
			panelSlot = null;
			animationPanel = null;
			tileSetPanel = null;
			levelTiles = null;
			followLevelTiles = null;

		}

		new MonochromaticPalette(9);
		new AnalogousPalette(6);
		new ComplementaryPalette(6);
		
		activeLineBounder.showLeftSideMover = 
		activeLineBounder.showTopSideMover = 
		activeLineBounder.showRightSideMover = 
		activeLineBounder.showBottomSideMover = false;
		
		theShapeBrush = new ShapesBrush(Map.of(
			"Ellipse" , () -> {
				
				Ellipse ellipse;
				try {
					
					ellipse = rendererMake(() -> {
						
						Artboard current = currentArtboard();
						if(current == null) return null;
						return withActiveCell(current.newEllipse());
					
					}).get();
					
				} catch (InterruptedException | ExecutionException e) {

					e.printStackTrace();
					ellipse = null;
					Engine.overrideBeginShutDown("Failed to create ellipse shape." , e);
					
				}
				
				return ellipse;

			} ,
			"Rectangle" , () -> {
				
				Rectangle rectangle;
				
				try {
					
					rectangle = rendererMake(() -> {
						
						Artboard current = currentArtboard();
						if(current == null) return null;
						return withActiveCell(current.newRectangle());
						
					}).get();
					
				} catch (InterruptedException | ExecutionException e) {

					e.printStackTrace();
					rectangle = null;
					Engine.overrideBeginShutDown("Failed to create rectangle shape." , e);
					
				}
				
				return rectangle;

			}
		));
		
		theLineBrush = new LinesBrush(Map.of(
			"Linear" , () -> {

				Artboard current = currentArtboard();
				return current != null ? withActiveCell(current.newLinearLine(currentColor)) : null;

			} ,
			"Bezier" , () -> {

				Artboard current = currentArtboard();
				return current != null ? withActiveCell(current.newBezierLine(currentColor)) : null;

			} ,
			"Curve" , () -> {

				Artboard current = currentArtboard();
				return current != null ? withActiveCell(current.newCurveLine(currentColor)) : null;

			}

		));
		
	}

	/**
	 * Called once per update to run the program's editor.
	 */
	public void update() {

		//sets the active artboard first
		findCurrentArtboard();
		
		//while a text note follows the cursor, clicks place it instead of using the brush
		if(textNotePlacer.active()) updateTextNotePlacer();
		//holding the pick cell control picks the palette cell under the cursor instead of using the brush
		else if(pickingPaletteCell()) pickPaletteCellUnderCursor();
		else {

			updateCurrentBrush();
			//add new events
			editArtboardOnControls();

		}
		
		updateEditorControls();
		updateSubregionOverlay();
		rightSidePanel.updateWindows();
		//handle them
		handleEvents();
		if(levelTiles.panel().showing()) rendererPost(followLevelTiles);
		//update the current project's animation if running
		playAnimation();
		//render events are posted, not waited on, so their script errors show on a later update
		showScriptErrors();

	}
	
	/**
	 * Pushes an event onto the event queue and the undo stack. If pushing {@code event} onto the undo stack causes another event to be 
	 * pushed off it and the removed event is an instance of {@code ShutDown}, it is shut down.
	 * 
	 * @param event any event
	 */
	public void eventPush(CSSSEvent event) {
		
		events.add(event);

		if(event.isTransientEvent) pushFreeEventEvent(event);
		else {

			//a new action invalidates anything that was undone, redoing those events would apply them to a state they weren't made for
			clearRedoStack();
			CSSSEvent oldEvent = undos.push(event);
			handleEjectedEvent(oldEvent , true);
			
		}

	}
	
	/**
	 * Empties the redo stack, freeing the memory of any events which should be shut down once they can no longer be redone.
	 */
	private void clearRedoStack() {

		if(redos.size() == 0) return;

		CSSSEvent x;
		while((x = redos.queue.get()) != null) if(x instanceof CSSSMemoryEvent asMemoryEvent && asMemoryEvent.isAny(SHUTDOWN_ON_REMOVE_FROM_REDO)) {

			if(asMemoryEvent.isRenderEvent) rendererPost(() -> asMemoryEvent.onStackClear(false));
			else asMemoryEvent.onStackClear(false);

		}

	}

	/**
	 * Receives all events ejected from either the undo or redo stack. When an event is ejected, it is checked for being a 
	 * {@link CSSSMemoryEvent}, in which case the semantics for shutting down events containing memory are carried out. 
	 * 
	 * @param event the event to handle
	 * @param justEjectedFromUndo if <code>true</code>, {@code event} is understood to have just been ejected from the undo stack, 
	 * 							  otherwise it is understood to have been ejected from the redo stack
	 */
	private void handleEjectedEvent(CSSSEvent event , boolean justEjectedFromUndo) {
		
		if(event instanceof CSSSMemoryEvent asMemoryEvent) {
			
			byte shutDownFromWhich = justEjectedFromUndo ? SHUTDOWN_ON_REMOVE_FROM_UNDO : SHUTDOWN_ON_REMOVE_FROM_REDO;
			
			if(asMemoryEvent.isAny(shutDownFromWhich)) eventPush(new ShutDownEventEvent(asMemoryEvent));
									
		}
		
	}
	
	/**
	 * Pushes a {@link ShutDownEventEvent} if {@code event} is a {@link CSSSMemoryEvent}.
	 * 
	 * @param event the event to shut down
	 */
	private void pushFreeEventEvent(CSSSEvent event) {

		if(event instanceof CSSSMemoryEvent asMemoryEvent) eventPush(new ShutDownEventEvent(asMemoryEvent));
			
	}
	
	/**
	 * Does the events pushed since the last call, in order: render events on the render thread, the others at once. {@link #update()} calls
	 * this every frame; the command line mode, which has no update, calls it after each command.
	 */
	public void handleEvents() {

		//polling rather than iterating then clearing, so an event pushed while this runs is handled instead of being cleared unhandled
		CSSSEvent next;
		while((next = events.poll()) != null) {

			CSSSEvent x = next;

			Runnable _do = Engine.isDebug() ? () -> {
				
				try {
					
					x._do();
				
				} catch(Exception e) {
					
					Logging.syserrln("Event excepted " + x);
					e.printStackTrace();
					
				}
				
			} : x::_do;
			
			if(x.isRenderEvent) engine.renderer().post(_do);
			else x._do();
			//counted once the event is done or queued to the renderer, so a preview rebuilt for this count is built after it
			editVersion++;

		}

	}
	
	//written by the render thread during editArtboardOnControls, which waits for it
	private volatile boolean drewThisFrame;

	/**
	 * Adds the selected color to the recent colors if the current brush draws with it: modifying brushes, flood fill and replace all.
	 */
	private void recordUsedColor(CSSSProject project) {

		if(!(currentBrush instanceof CSSSModifyingBrush || currentBrush instanceof Flood_FillBrush || currentBrush instanceof Replace_AllBrush)) {

			return;

		}

		//the eraser draws with transparency, a palette cell isn't a color of the picker, and a nonvisual value isn't a color at all
		if(currentBrush instanceof EraserBrush || usingPaletteCell() || nonVisualLayerActive()) return;

		if(project != recentColorsProject) {

			recentColors.clear();
			recentColorsProject = project;

		}

		recentColors.use(currentColor);

	}

	/**
	 * Returns the colors most recently drawn with in the current project, newest first.
	 *
	 * @return The recent colors.
	 */
	public AutoPalette recentColors() {

		if(project() != recentColorsProject) {

			recentColors.clear();
			recentColorsProject = project();

		}

		return recentColors;

	}

	private void editArtboardOnControls() {

		CSSSProject project = project();
		
		if(project == null) return;
		
		Artboard current = project.currentArtboard();

		float[] cursor = engine.getCursorWorldCoords();			
		
		if(current == null || !current.isCursorInBounds(cursor)) return;
		//a script brush that raised isn't used again before the end of this update replaces it
		if(scriptBrushFailed && currentBrush == theScriptBrush) return;
		//the active layer can change to a nonvisual one while a brush only colors can use is chosen
		if(!brushAllowed(currentBrush)) currentBrush = thePencilBrush;
		
		int[] pixelIndex = current.worldToPixelIndices(cursor);
		
		Artboard finalCurrent = current;
		drewThisFrame = false;
		
		//TODO: make these only go to the renderer if needed
		try {
			
			engine.renderer().post(() -> {

				CSSSBrush brush = currentBrush;

				try {

					boolean canUse = brush.canUse(finalCurrent , this , pixelIndex[0] , pixelIndex[1]);
					if(canUse) {

						drewThisFrame = true;
						CSSSEvent event = brush.use(finalCurrent , this , pixelIndex[0] , pixelIndex[1]);
						//a script's events are wrapped so their errors are reported and their memory freed
						if(brush != theScriptBrush) eventPush(event);
						else if(event != null) eventPush(new ScriptEvent(scriptBrushFileName , event));

					}

				} catch(Exception e) {

					if(brush == theScriptBrush) scriptBrushRaised(e);
					else if(Engine.isDebug()) {

						Logging.syserrln("Brush _do failed for brush " + brush);
						e.printStackTrace();

					} else throw e;

				}

			}).get();
			
			if(drewThisFrame) recordUsedColor(project);
			
		} catch (InterruptedException | ExecutionException e) {
			
			e.printStackTrace();
			Engine.overrideBeginShutDown("Brush excepted", e);
			
		} 
		
	

	}

	/**
	 * Handles undo and redo based on the state of the undo and redo keys.
	 */
	private void updateEditorControls() {

		if(Control.PRELIM.pressed() && Control.PRELIM2.pressed()) {
			
			if(Control.UNDO.pressed()) handleEjectedEvent(undo(), false);
			else if (Control.REDO.pressed()) handleEjectedEvent(redo(), true);
		
		} else if (Control.PRELIM.pressed()) {
			
			if(Control.UNDO.struck()) handleEjectedEvent(undo(), false);
			else if (Control.REDO.struck()) handleEjectedEvent(redo(), true);
		
		}
		
		/*
		 * The pan is measured from the cursor position the camera last followed, in screen space. The engine's previous cursor position is
		 * read at the end of the loop, after rendering, so any movement between this read and that one was dropped, which made panning
		 * stutter and lag behind the cursor, worst when frames take long.
		 */
		if(Control.TRANSLATE_CAMERA.pressed()) {

			window.cursorPosition(panCursor , 0);
			if(panning) {

				engine.screenToWorld((float) panCursor[0] , (float) panCursor[1] , panWorldTo);
				engine.screenToWorld((float) panFromX , (float) panFromY , panWorldFrom);
				engine.camera().translate(panWorldTo[0] - panWorldFrom[0] , panWorldTo[1] - panWorldFrom[1] , 0f);

			}

			panFromX = panCursor[0];
			panFromY = panCursor[1];
			panning = true;
			//this code can be used to translate the views of the animation panel and palette panel, but its janky
//			if(!engine.isCursorHoveringUI()) 
//			else {
//			
//				if(cursorHoveringAnimationFramePanel()) animationPanel.translate(xTranslation, yTranslation);
//				else if (cursorHoveringPaletteUI()) paletteUI.translate(xTranslation, yTranslation);
//				
//			}

		} else panning = false;

		if(currentBrush instanceof Select_AreaBrush asSelecting) {

			if(Control.SELECTION_AREA_UP.struck()) asSelecting.translate(0, 1);
			if(Control.SELECTION_AREA_DOWN.struck()) asSelecting.translate(0, -1);
			if(Control.SELECTION_AREA_LEFT.struck()) asSelecting.translate(-1, 0);
			if(Control.SELECTION_AREA_RIGHT.struck()) asSelecting.translate(1, 0);
			
		}
		
		if(currentBrush instanceof CSSSModifyingBrush asModifying) {
			
			int radius = asModifying.radius();
			if(Control.INCREASE_BRUSH_SIZE.struck() && radius < maxBrushRadius()) asModifying.radius(radius + 1);
			if(Control.DECREASE_BRUSH_SIZE.struck() && radius > 0) asModifying.radius(radius - 1);
			
		}
				
	}

	/**
	 * Renders all NanoVG render callbacks currently pushed. 
	 * 
	 * @param frame a frame for rendering
	 */
	public void renderNanoVGCallbacks(SCNanoVGFrame frame) {
		
		while(!nanoVGRenderCallbacks.isEmpty()) nanoVGRenderCallbacks.pop().accept(frame);
		
	}
	
	private void findCurrentArtboard() {

		CSSSProject project = project();
		
		if(project == null) return;
		
		float[] cursor = engine.getCursorWorldCoords();			
		
		if(project.freemoveMode() && Control.ARTBOARD_INTERACT.struck()) {
			
			if(project.currentArtboard() == null) project.setCurrentArtboardByMouse(cursor[0], cursor[1]); 
			else project.currentArtboard(null);
			return;		
			
		}
		
		if(!cursorInBoundsForBrush() || currentBrush == null) return;
		//a stroke of the level tiles brush stays on the level it started on
		if(currentBrush == theTilesBrush && levelTiles.stroking()) return;
		//the break apart brush picks cells of the artboard being broken apart, whichever artboard is current
		if(currentBrush == theSelectSelectorBrush) return;

		if(Control.ARTBOARD_INTERACT.pressed()) setCurrentArtboard(cursor);
		
	}
	
	/**
	 * Updates the current brush if it is a stateful brush.
	 */
	private void updateCurrentBrush() {
		
		if(currentBrush == null) return;
		
		if(currentBrush.stateful && !(scriptBrushFailed && currentBrush == theScriptBrush)) {

			try {
				
				rendererPost(() -> {

					CSSSBrush brush = currentBrush;

					try {

						brush.update(currentArtboard() , this);

					} catch(Exception e) {

						if(brush == theScriptBrush) scriptBrushRaised(e);
						else if(Engine.isDebug()) {

							Logging.syserrln("Brush update failed for brush " + brush);
							e.printStackTrace();

						} else throw e;

					}

				}).get();
				
			} catch (InterruptedException | ExecutionException e) {

				e.printStackTrace();
				
			}
		
		}
		
		if(currentBrush instanceof ShapesBrush && activeShape != null) pushNanoRenderCallback(this::boxOnActiveShape);
		if(currentBrush instanceof LinesBrush && activeLine != null) pushNanoRenderCallback(this::boxOnActiveLine);

		//the RHS panel sets the hovered object again each frame it lays out the row
		if(hoveredObject != null) {

			outlinedObject = hoveredObject;
			outlinedObjectArtboard = hoveredObjectArtboard;
			hoveredObject = null;
			pushNanoRenderCallback(outlineHoveredObject);

		}
		
		Artboard current = currentArtboard();
		if(currentBrush instanceof CSSSModifyingBrush modifingBrush && current != null) {
			
			//update the bounder
			float[] cursorPosition = engine.getCursorWorldCoords();
			int radius = modifingBrush.radius();

			modifyingBounder.LX(cursorPosition[0] - radius -.5f);
			modifyingBounder.RX(cursorPosition[0] + radius +.5f);
			modifyingBounder.BY(cursorPosition[1] - radius -.5f);
			modifyingBounder.TY(cursorPosition[1] + radius +.5f);
			
		}
			
	}
	
	/*
	 * Whether the pick cell control is held while the painter's palette is showing and a visual layer of an artboard is being drawn on.
	 */
	private boolean pickingPaletteCell() {

		if(!Control.PICK_PALETTE_CELL.pressed() || !leftSidePanel.paintersPaletteShowing()) return false;
		CSSSProject project = project();
		return project != null && !project.paletteEditing();

	}

	/*
	 * Picks the cell of the palette the pixel under the cursor uses, in the active layer or else the highest layer with a pixel there, on a
	 * click.
	 */
	private void pickPaletteCellUnderCursor() {

		if(!Control.ARTBOARD_INTERACT.struck() || !cursorInBoundsForBrush()) return;
		Artboard current = currentArtboard();
		float[] cursor = engine.getCursorWorldCoords();
		if(current == null || !current.isActiveLayerVisual() || !current.isCursorInBounds(cursor)) return;

		current.worldToPixelIndices(cursor[0] , cursor[1] , cursorPixel);
		int x = cursorPixel[0] , y = cursorPixel[1];

		try {

			LookupPixel lookup = rendererMake(() -> {

				LayerPixel pixel = current.activeLayer().get(x , y);
				return pixel != null ? (LookupPixel) pixel : current.getHighestRankingLookupForLayerModification(x , y);

			}).get();

			if(lookup != null) eventPush(new SetActiveColorEvent(this , new IndexPixel(lookup.unsignedLookupX() , lookup.unsignedLookupY())));

		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();

		}

	}

		/**
	 * Invokes the most recent event's undo code.
	 * 
	 * @return The event that was ejected from the redo stack as a result of undoing the event that got undone, or <code>null</code> if either the undo
	 * 		   stack is empty or it is not at capacity, so no event has to be ejected.
	 */
	public CSSSEvent undo() {

		//while a lasso is being made, undo takes its last point back instead of undoing an event
		if(currentBrush instanceof Select_AreaBrush selectArea && selectArea.lassoInProgress()) {

			rendererPost(selectArea::undoLassoPoint);
			return null;

		}

		//anything lifted by the select area brush was captured before the state undo is about to change
		cancelSelectAreaBrush();
		cancelTextNotePlacer();
		CSSSEvent ejected = undos.undo(engine.renderer() , redos);
		editVersion++;
		return ejected;
		
	}
	
	/**
	 * Redoes the most recently undone event's code.
	 * 
	 * @return The event that was ejected from the undo stack as a result of redoing the event that got redone, or <code>null</code> if either the redo
	 * 		   stack is empty or it is not at capacity, so no event has to be ejected. 
	 */
	public CSSSEvent redo() {

		cancelSelectAreaBrush();
		cancelTextNotePlacer();
		CSSSEvent ejected = redos.redo(engine.renderer() , undos);
		editVersion++;
		return ejected;

	}

	/**
	 * Undoes the most recent event as the undo control does, freeing whatever event that pushes off the redo stack. Used by the command
	 * line mode, which has no controls.
	 *
	 * @return Whether there was an event to undo.
	 */
	public boolean undoStep() {

		if(undos.size() == 0) return false;
		handleEjectedEvent(undo() , false);
		return true;

	}

	/**
	 * Redoes the most recently undone event as the redo control does, freeing whatever event that pushes off the undo stack. Used by the
	 * command line mode, which has no controls.
	 *
	 * @return Whether there was an event to redo.
	 */
	public boolean redoStep() {

		if(redos.size() == 0) return false;
		handleEjectedEvent(redo() , true);
		return true;

	}

	/**
	 * Returns how many changes can be undone. Used by the command line mode's {@code -verbose}.
	 *
	 * @return The number of undo steps.
	 */
	public int undoSteps() {

		return undos.size();

	}

	/**
	 * Returns how many undone changes can be redone. Used by the command line mode's {@code -verbose}.
	 *
	 * @return The number of redo steps.
	 */
	public int redoSteps() {

		return redos.size();

	}

	/**
	 * Passes each error scripts reported since the last call to {@code receiver}, as the script's name and the message, and forgets them.
	 * The editor's update shows them as notifications; the command line mode, which has no update, reports them itself.
	 *
	 * @param receiver receives each script's name and message
	 */
	public void drainScriptErrors(BiConsumer<String , String> receiver) {

		ScriptErrors.drain(receiver);

	}

	/**
	 * Gets the project's current animation and attempts to play it, only happening if the animation is in the playing state.
	 */
	void playAnimation() {
	
		Animation current = engine.currentAnimation();
		if(current != null && current.playing()) { 
			
			engine.realtimeMode(true);
			current.update();
			
		} else engine.realtimeMode(false);
		
	}
	
	/**
	 * Draws the current level's grid and what a click would do, while the Level Tiles panel is open.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 */
	@RenderThreadOnly public void renderLevelTilesOverlay(SCNanoVGFrame frame) {

		if(!isLevelTilesShowing() || project() == null) return;
		levelTiles.render(frame);

	}

	/**
	 * Passes the cursor and buttons to the current level's brush. The Tiles brush calls this from its update, on the render thread.
	 */
	@RenderThreadOnly public void updateLevelTilesBrush() {

		levelTiles.follow(currentArtboard());
		levelTiles.updateBrush();

	}

	/**
	 * Draws the thumbnails of the tile set panel if they are out of date.
	 *
	 * @return Whether anything was drawn.
	 */
	@RenderThreadOnly public boolean renderTileThumbnails() {

		CSSSProject project = project();
		return project != null && tileThumbnails.render(project , project.currentTileSet() , editVersion);

	}

	/**
	 * Frees the thumbnails of the tile set panel.
	 */
	@RenderThreadOnly public void shutDownTileThumbnails() {

		tileThumbnails.shutDown();

	}

	/**
	 * Sets the tile set the terrain editor shows thumbnails of. Call it each frame the terrain editor is laid out; it is cheap.
	 *
	 * @param set a tile set of the current project, or {@code null} once no terrain editor is open
	 */
	public void showTerrainThumbnails(TileSet set) {

		terrainThumbnailSet = set;

	}

	/**
	 * Returns the terrain editor's thumbnail of a tile's artboard.
	 *
	 * @param board an artboard of the set given to {@link #showTerrainThumbnails}
	 * @return OpenGL ID of a 64 by 64 texture, or 0 if it hasn't been drawn yet.
	 */
	public int terrainThumbnail(Artboard board) {

		return terrainThumbnails.texture(board);

	}

	/**
	 * Draws the terrain editor's thumbnails if one is open and they are out of date.
	 *
	 * @return Whether anything was drawn.
	 */
	@RenderThreadOnly public boolean renderTerrainThumbnails() {

		CSSSProject project = project();
		TileSet set = terrainThumbnailSet;
		return project != null && set != null && project.getTileSets().contains(set) && terrainThumbnails.render(project , set , editVersion);

	}

	/**
	 * Frees the terrain editor's thumbnails.
	 */
	@RenderThreadOnly public void shutDownTerrainThumbnails() {

		terrainThumbnails.shutDown();

	}

	/**
	 * Renders the outline of the artboard under the cursor if the current brush is the add frame brush.
	 *
	 * @param frame a NanoVG frame to render with
	 */
	@RenderThreadOnly public void renderAddFrameBrush(SCNanoVGFrame frame) {
		
		if(currentBrush == theAddFrameBrush) theAddFrameBrush.render(frame , this);
		
	}
	
	/**
	 * Renders the Select Area selection's outline while the Select Area brush is current, and also while the script brush is, so the user
	 * sees what a script reading the selection will act on.
	 * 
	 * @param frame a NanoVG frame to render with
	 */
	@RenderThreadOnly public void renderSelectingBrushBounder(SCNanoVGFrame frame) {
		
		if(currentBrush == theSelectAreaBrush) theSelectAreaBrush.renderBounder(frame);
		else if(currentBrush != null && currentBrush == theScriptBrush) theSelectAreaBrush.renderSelectionOutline(frame , this);
		
	}
	
	/**
	 * Renders the selectors of the break apart menu, if it is open.
	 *
	 * @param frame a NanoVG frame to render with
	 */
	@RenderThreadOnly public void renderBreakApartPreview(SCNanoVGFrame frame) {

		breakApartRender.render(frame);

	}

	/**
	 * Draws the results of NVQ previews that are showing: the condition highlight and the overlap tester.
	 *
	 * @param frame a NanoVG frame to render with
	 */
	@RenderThreadOnly public void renderNVQOverlays(SCNanoVGFrame frame) {

		nvqOverlay.render(frame);

	}

	/**
	 * Returns the NVQ document of the current project that previews query.
	 *
	 * @return The preview document's keeper.
	 */
	public NVQPreview nvqPreview() {

		return nvqPreview;

	}

	/**
	 * Returns what draws NVQ preview results over the canvas.
	 *
	 * @return The NVQ overlay.
	 */
	public NVQOverlay nvqOverlay() {

		return nvqOverlay;

	}

	/**
	 * Returns a number that goes up each time an event is done, undone or redone.
	 *
	 * @return The edit count.
	 */
	public long editVersion() {

		return editVersion;

	}

	/**
	 * Opens the overlap tester, which places masks of two artboards against each other and shows what NVQ's overlap queries report.
	 *
	 * @param layerType the layer type both masks start on
	 */
	public void startOverlapTester(NonVisualLayerPrototype layerType) {

		engine.startOverlapTester(layerType);

	}

	/**
	 * Opens the menu that gives a nonvisual value to every texel with art on every artboard, as a starting point for data like hurtboxes.
	 */
	public void startApplyNonVisualValue() {

		engine.startApplyNonVisualValue();

	}

	/**
	 * Sets what the break apart preview shows, or {@code null} to hide it.
	 *
	 * @param preview the current settings of the break apart menu, or {@code null}
	 */
	public void breakApartPreview(BreakApartLayout.Preview preview) {

		breakApartRender.preview(preview);

	}

	/**
	 * Makes the break apart brush the current brush, sending its clicks to {@code target}, until {@link #endBreakApartBrush()}. The animation
	 * and Level Tiles panels are closed first, since each allows only its own brush, and neither can be opened until then.
	 *
	 * @param target the break apart menu
	 */
	public void beginBreakApartBrush(BreakApartBrushTarget target) {

		//closing them first puts back the brush they replaced, which is the one to remember
		hideAnimationPanel();
		hideLevelTilesPanel();

		if(breakApartBrushTarget == null) brushBeforeBreakApart = currentBrush;
		breakApartBrushTarget = target;
		setBrushTo(theSelectSelectorBrush);

	}

	/**
	 * Stops the break apart brush and goes back to the brush used before it, or the pencil if that brush can't be used now.
	 */
	public void endBreakApartBrush() {

		if(breakApartBrushTarget == null) return;

		breakApartBrushTarget = null;
		breakApartRender.clearHover();
		setBrushTo(brushBeforeBreakApart != null && brushAllowed(brushBeforeBreakApart) ? brushBeforeBreakApart : thePencilBrush);

	}

	/**
	 * Returns where the break apart brush sends its clicks, or {@code null} if it isn't in use.
	 *
	 * @return The break apart menu while one of its groups selects by brush, or {@code null}.
	 */
	public BreakApartBrushTarget breakApartBrushTarget() {

		return breakApartBrushTarget;

	}

	/**
	 * Outlines the cell under the break apart brush.
	 *
	 * @param left left world coordinate of the cell
	 * @param bottom bottom world coordinate of the cell
	 * @param right right world coordinate of the cell
	 * @param top top world coordinate of the cell
	 * @param color RGBA color of the outline
	 */
	public void breakApartHover(float left , float bottom , float right , float top , int color) {

		breakApartRender.hover(left , bottom , right , top , color);

	}

	/**
	 * Stops outlining a cell under the break apart brush.
	 */
	public void clearBreakApartHover() {

		breakApartRender.clearHover();

	}

	/**
	 * Returns how many selectors of {@code preview} are empty, or 0 if they have not been checked yet.
	 *
	 * @param preview a preview of the break apart menu
	 * @return Number of empty selectors.
	 */
	public int numberEmptyBreakApartSelectors(BreakApartLayout.Preview preview) {

		return breakApartRender.numberEmpty(preview);

	}
	
	/**
	 * Draws the rendered region for the selection region.
	 */
	@RenderThreadOnly public void renderSelectingBrushRender() {
		
		if(currentBrush == theSelectAreaBrush) Select_AreaBrush.renderSelectionRegion();
		
	}
	
	/**
	 * Renders the frame of the modifying brush bounder iff the current brush is a modifying brush.
	 * 
	 * @param frame the NanoVG frame
	 */
	@RenderThreadOnly public void renderModifyingBrushBounder(SCNanoVGFrame frame) {
		
		if(!engine.isCursorHoveringUI() && currentBrush instanceof CSSSModifyingBrush && currentArtboard() != null) modifyingBounder.render(frame);
		
	}
	
	/**
	 * Returns the current brush.
	 * 
	 * @return The current brush.
	 */
	public CSSSBrush currentBrush() {
		
		return currentBrush;
		
	}
		
	/**
	 * Sets the current brush to {@link cs.csss.annotation.Nullable @Nullable} {@code brush}.
	 * 
	 * @param brush a {@code @Nullable} brush to make active
	 */
	public void setBrushTo(CSSSBrush brush) {

		//while the animation panel is open, clicking artboards adds them to the animation, so no other brush can be used
		if(isAnimationPanelShowing() && brush != theAddFrameBrush) return;
		//and while the Level Tiles panel is open, clicking artboards paints their levels
		if(isLevelTilesShowing() && brush != theTilesBrush) return;
		//and while a break apart group selects by brush, clicking the artboard picks its selectors
		if(breakApartBrushTarget != null && brush != theSelectSelectorBrush) return;
		if(brush != null && !brushAllowed(brush)) return;

		//leaving the select area brush puts back anything it had picked up
		if(brush != currentBrush) {

			cancelSelectAreaBrush();
			cancelTextNotePlacer();

		}

		this.currentBrush = brush;

	}

	private void cancelTextNotePlacer() {

		if(textNotePlacer.active()) rendererPost(textNotePlacer::cancel);

	}

	private void updateTextNotePlacer() {

		try {

			rendererPost(() -> textNotePlacer.update(this)).get();

		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();

		}

	}

	/**
	 * Opens the text menu for making new text, unless a text menu is open.
	 */
	public void startTextMenu() {

		engine.startTextMenu(null);

	}

	/**
	 * Opens the text menu for editing a text note, unless a text menu is open.
	 *
	 * @param note a note of the current project
	 */
	public void startEditTextNote(TextNote note) {

		engine.startTextMenu(note);

	}

	/**
	 * Makes colors, such as rasterized text, follow the cursor with the select area brush until a left click pastes them into the artboard
	 * under the cursor. The colors replace the contents of the clipboard.
	 *
	 * @param colors grid indexed {@code [row][column]} from the bottom left in the format of the visual palette, {@code null} where there
	 * 				 is no pixel
	 */
	public void floatIntoArtboard(ColorPixel[][] colors) {

		clipboard.setVisual(colors);
		//the select area brush can't be chosen while the animation or Level Tiles panel is open
		if(animationPanel.showing()) toggleAnimationPanel();
		hideLevelTilesPanel();
		setBrushTo(theSelectAreaBrush);
		theSelectAreaBrush.floatClipboard();

	}

	/**
	 * Makes a new text note follow the cursor until a left click adds it to the current project.
	 *
	 * @param note a note that is in no project
	 */
	public void placeNewTextNote(TextNote note) {

		CSSSProject project = project();
		if(project == null) return;
		rendererPost(() -> textNotePlacer.startNew(project , note));

	}

	/**
	 * Makes a text note of the current project follow the cursor until a left click places it.
	 *
	 * @param note a note of the current project
	 */
	public void moveTextNote(TextNote note) {

		CSSSProject project = project();
		if(project == null) return;
		rendererPost(() -> textNotePlacer.startMove(project , note));

	}

	/**
	 * Draws the text notes of the current project and a new note being placed.
	 *
	 * @param projection projection matrix of the camera
	 * @param view view matrix of the camera
	 */
	@RenderThreadOnly public void renderTextNotes(Matrix4f projection , Matrix4f view) {

		CSSSProject project = project();
		if(project != null) project.renderTextNotes(projection , view);
		textNotePlacer.render(projection , view);

	}

	/**
	 * Cancels any move, scale, rotate or floating paste the select area brush is in the middle of, if it is the current brush.
	 */
	private void cancelSelectAreaBrush() {

		if(currentBrush instanceof Select_AreaBrush selectArea) rendererPost(selectArea::cancel);

	}

	/**
	 * Returns the clipboard used by the select area brush.
	 *
	 * @return The clipboard.
	 */
	public RegionClipboard clipboard() {

		return clipboard;

	}

	/**
	 * Returns the Select Area brush's selection, which may be inactive.
	 *
	 * @return The Select Area selection.
	 */
	public PixelSelection selectAreaSelection() {

		return theSelectAreaBrush.selection();

	}

	/**
	 * Returns whether pixels copied from an artboard into the palette are pointed at the cells they were copied into, which only happens
	 * while the primary palette is shown.
	 *
	 * @return Whether imports into the palette remap their source pixels.
	 */
	public boolean remapImports() {

		return remapImports;

	}

	/**
	 * Sets whether pixels copied from an artboard into the palette are pointed at the cells they were copied into.
	 *
	 * @param remap whether imports remap their source pixels
	 */
	public void remapImports(boolean remap) {

		remapImports = remap;

	}

	/**
	 * Returns whether the Select Area selection can be copied into a subregion of the palette: it is on an artboard rather than the palette,
	 * and that artboard's active layer is visual and shown.
	 *
	 * @return Whether {@link #importSelectionInto(Subregion)} would copy anything.
	 */
	public boolean canImportSelection() {

		PixelSelection selection = theSelectAreaBrush.selection();
		if(!selection.active() || selection.artboard() instanceof PaletteArtboard) return false;
		Artboard artboard = selection.artboard();
		return artboard.isActiveLayerVisual() && !artboard.activeLayer().hiding();

	}

	/**
	 * Copies the active layer's pixels in the Select Area selection into the shown palette with its top left corner at the top left of
	 * {@code region}, cut to the size of {@code region}, and points the copied pixels at their new cells if {@link #remapImports()}.
	 *
	 * @param region a subregion of the current project's palettes
	 */
	public void importSelectionInto(Subregion region) {

		CSSSProject project = project();
		if(project == null || !canImportSelection()) return;

		PixelSelection selection = theSelectAreaBrush.selection();
		Artboard artboard = selection.artboard();
		int leftX = selection.leftX() , bottomY = selection.bottomY() , width = selection.width() , height = selection.height();
		boolean remap = remapImports;
		boolean[][] mask = selection.mask();

		rendererPost(() -> {

			PaletteArtboard canvas = project.paletteSet().shown().canvas();
			ArtboardPalette palette = canvas.activeLayer().palette();

			//images read from the top, so a selection taller than the subregion loses its bottom rows
			int keptWidth = Math.min(width , region.width()) , keptHeight = Math.min(height , region.height());
			int keptBottomY = bottomY + height - keptHeight;

			ColorPixel[][] colors = RegionClipboard.colorsOf(artboard , leftX , keptBottomY , keptWidth , keptHeight);
			LookupPixel[][] contents = new LookupPixel[keptHeight][keptWidth];
			for(int row = 0 ; row < keptHeight ; row++) for(int col = 0 ; col < keptWidth ; col++) {

				//a lasso only copies the pixels inside its shape
				boolean selected = mask == null || mask[row + keptBottomY - bottomY][col];
				if(selected && colors[row][col] != null) contents[row][col] = palette.putOrGetColors(colors[row][col]);

			}

			eventPush(new ImportToPaletteEvent(
				canvas ,
				region.leftX() ,
				region.bottomY() + region.height() - keptHeight ,
				contents ,
				new RegionClipboard.Source(artboard , artboard.activeLayer() , leftX , keptBottomY) ,
				remap
			));

		});

	}
	
	/**
	 * Gets the {@link cs.csss.annotation.Nullable @Nullable} current artboard, which is {@code null} if no artboard is active. 
	 * 
	 * @return The {@code @Nullable} current artboard, which can be null.
	 */
	public Artboard currentArtboard() {
	
		CSSSProject currentProject = engine.currentProject();
		if(currentProject != null) return currentProject.currentArtboard();
		return null;
		
	}
	
	/**
	 * Returns a {@code Pixel} which contains <em>either</em> channel values or lookup values depending upon the current state of the editor. If you
	 * invoke this method, you need to use {@code instanceof} to check whether the received pixel is a lookup pixel or a color pixel.
	 *  
	 * @return Abstract {@code Pixe} containing values for the active color.
	 */
	public Pixel currentColor() {

		return usingPaletteCell() ? currentColorIndices : currentColor;

	}

	/**
	 * Returns whether brushes draw with a cell of the palette rather than a color: a cell was picked last, and an artboard's visual layer
	 * is being drawn on rather than the palette editor's palette.
	 *
	 * @return Whether {@link #currentColor()} is a palette cell.
	 */
	public boolean usingPaletteCell() {

		if(!referencingPaletteDirectly || currentColorIndices == null) return false;
		CSSSProject project = project();
		if(project == null || project.paletteEditing()) return false;
		Artboard current = project.currentArtboard();
		return current == null || current.isActiveLayerVisual();

	}

	/**
	 * Returns the cell of the palette most recently picked, whether or not brushes are drawing with it, or {@code null} if none was.
	 *
	 * @return The active cell, or {@code null}.
	 */
	public LookupPixel activeCell() {

		return currentColorIndices;

	}

	/**
	 * Picks cell {@code (x , y)} of the palette. Outside the palette editor brushes then draw with the cell, and it becomes the newest of
	 * the recent cells. In the palette editor, which edits colors, the color picker takes the cell's color instead.
	 *
	 * @param x x index of a cell
	 * @param y y index of a cell
	 */
	public void selectPaletteCell(int x , int y) {

		CSSSProject project = project();
		if(project == null) return;

		if(project.paletteEditing()) {

			ColorPixel color = project.paletteSet().shown().palette().get(x , y);
			setSelectedColor(color);
			if(leftSidePanel != null) leftSidePanel.setColor(color);
			return;

		}

		currentColorIndices = new IndexPixel(x , y);
		referencingPaletteDirectly = true;

		if(project != recentCellsProject) {

			numberRecentCells = 0;
			recentCellsProject = project;

		}

		int packed = y * 256 + x;
		int found = numberRecentCells;
		for(int i = 0 ; i < numberRecentCells ; i++) if(recentCells[i] == packed) found = i;
		int last = Math.min(found , RECENT_CELLS - 1);
		for(int i = last ; i > 0 ; i--) recentCells[i] = recentCells[i - 1];
		recentCells[0] = packed;
		if(found == numberRecentCells && numberRecentCells < RECENT_CELLS) numberRecentCells++;

	}

	/**
	 * Returns how many recent cells there are for the current project.
	 *
	 * @return Number of recent cells.
	 */
	public int numberRecentCells() {

		return project() == recentCellsProject ? numberRecentCells : 0;

	}

	/**
	 * Returns a recent cell as {@code y * 256 + x}, newest first.
	 *
	 * @param index index of a recent cell, below {@link #numberRecentCells()}
	 * @return The recent cell.
	 */
	public int recentCell(int index) {

		return recentCells[index];

	}

	/*
	 * Gives a new shape or line the active cell if brushes draw with one, so it draws with that cell rather than a color.
	 */
	private <T extends LiveObject> T withActiveCell(T object) {

		if(object == null || !usingPaletteCell()) return object;
		LookupPixel cell = currentColorIndices;
		if(object instanceof Line asLine) asLine.cell(cell);
		else if(object instanceof Shape asShape) {

			asShape.borderCell(cell);
			asShape.fillCell(cell);

		}

		return object;

	}
	
	/**
	 * Returns a {@link cs.csss.project.ArtboardPalette.PalettePixel PalettePixel} containing the colors of the currently selected color in
	 * the color picker in the left hand side panel or the color chosen from.
	 * 
	 * @return A created palette pixel.
	 */
	public Pixel selectedColorValues() {
		
		return currentColor; 
		
	}

	/**
	 * Returns the lookup pixel containing the indices for the active color. 
	 * 
	 * @return A lookup pixel containing the indices of the active color.
	 */
	public Pixel selectedColorIndices() {
		
		return currentColorIndices;
		
	}
	
	/**
	 * Returns the undo stack's capacity.
	 * 
	 * @return The undo stack's capacity.
	 */
	public int undoCapacity() {
		
		return undos.capacity();
		
	}
	
	/**
	 * Returns the redo stack's capacity.
	 * 
	 * @return The redo stack's capacity.
	 */
	public int redoCapacity() {
		
		return redos.capacity();
		
	}
	
	/**
	 * Returns the number of elements in the undo stack.
	 * 
	 * @return Number of elements in the undo stack.
	 */
	public int undoSize() {
		
		return undos.size();
				
	}

	/**
	 * Returns the number of elements in the redo stack.
	 * 
	 * @return Number of elements in the redo stack.
	 */
	public int redoSize() {
		
		return redos.size();
		
	}
	
	/**
	 * Sets the capacity of both the undo and redo stack.
	 * 
	 * @param size new capacity for the stacks
	 */
	public void setUndoAndRedoCapacity(int size) {
		
		clearEventStructures();
		redos = new UndoRedoStack(size);
		undos = new UndoRedoStack(size);
		
	}
	
	/**
	 * Clears the undo and redo stacks, freeing any memory their events held.
	 */
	public void clearEventStructures() {
		
		handleEvents();
		
		while(redos.size() > 0) if(redos.queue.get() instanceof CSSSMemoryEvent asMemoryEvent && asMemoryEvent.isAny(SHUTDOWN_ON_REMOVE_FROM_REDO))  { 
			
			if(asMemoryEvent.isRenderEvent) rendererPost(() -> asMemoryEvent.onStackClear(false));
			else asMemoryEvent.onStackClear(false);
		
		}
		
		while(undos.size() > 0) if(undos.queue.get() instanceof CSSSMemoryEvent asMemoryEvent && asMemoryEvent.isAny(SHUTDOWN_ON_REMOVE_FROM_UNDO)) { 
			
			if(asMemoryEvent.isRenderEvent) rendererPost(() -> asMemoryEvent.onStackClear(true));
			else asMemoryEvent.onStackClear(true);
		
		}
		
	}
		
	/**
	 * Sets the active colors of the color picker in the left hand side panel to {@code pixel}.
	 * 
	 * @param pixel a new color to be selected in the left hand side panel
	 */
	public void setLHSSelectedColor(final ColorPixel pixel) {
		
		if(leftSidePanel != null) leftSidePanel.setColor(pixel);
	
	}

	/**
	 * Sets the active colors of the color picker in the left hand side panel to {@code pixel}.
	 * 
	 * @param r red channel of the new color
	 * @param g green channel of the new color
	 * @param b blue channel of the new color
	 * @param a alpha channel of the new color
	 */
	public void setLHSSelectedColor(byte r , byte g , byte b , byte a) {
		
		if(leftSidePanel != null) leftSidePanel.setColor(r , g , b,  a);
	
	}
	
	/**
	 * Sets the color the editor considers to be the current color value.
	 * 
	 * @param other source for the channel values of the pixel now considered to be the selected color
	 */
	public void setSelectedColor(ColorPixel other) {
		
		CSSSProject project = engine.currentProject();
		if(project == null) return;

		byte zero = (byte)0;
		switch(project.getChannelsPerPixelOfCurrentLayer()) {
			case 1 -> setSelectedColor(other.r() , zero , zero , zero);
			case 2 -> setSelectedColor(other.r() , other.g() , zero , zero);
			case 3 -> setSelectedColor(other.r() , other.g() , other.b() , zero);
			case 4 -> setSelectedColor(other.r() , other.g() , other.b() , other.a());
		}
				
	}
	
	public void setSelectedColor2(Pixel pixel) {
		
		if(pixel instanceof ColorPixel asColor) {
			
			setSelectedColor(asColor.r() , asColor.g() , asColor.b() , asColor.a());
			if(leftSidePanel != null) leftSidePanel.setColor(asColor.r() , asColor.g() , asColor.b() , asColor.a());
			
		//a cell picked from the palette, such as by the eye dropper
		} else if (pixel instanceof LookupPixel asLookup) selectPaletteCell(asLookup.unsignedLookupX() , asLookup.unsignedLookupY());
		
	}
	
	/**
	 * Sets the color the editor considers to be the current color value.
	 * 
	 * @param r red channel for the new selected color
	 * @param g green channel for the new selected color
	 * @param b blue channel for the new selected color
	 * @param a alpha channel for the new selected color
	 */
	public void setSelectedColor(byte r , byte g , byte b , byte a) {

		ArtboardPalette current = currentPalette();
		if(current == null) return;
		currentColor.set(r, g, b, a);
		//a color was picked, so brushes draw with it rather than a palette cell
		referencingPaletteDirectly = false;

	}
	
	/**
	 * Returns the current project, which can be {@code null} is none is present.
	 * 
	 * @return The current project if one exists, or {@code null}.
	 */
	public CSSSProject project() {
	
		return engine.currentProject();
		
	}

	void setCurrentProject(CSSSProject project) {
		
		engine.currentProject(project);

	}
	
	/* OPERATIONS */
	
	/**
	 * Creates a project immediately, saving the time of going through menus.
	 * @throws DebugDisabledException 
	 */
	public void requestDebugProject() throws DebugDisabledException {

		if(!Engine.isDebug()) throw new DebugDisabledException(this);
		
		try {

			//built on the render thread, but made current here so the previous project's events are cleared on this thread
			setCurrentProject(rendererMake(() -> {

				CSSSProject project = new CSSSProject(engine , "debug proj" , 4);
				project.initialize();
				project.createVisualLayer("Layer 1");
				project.createVisualLayer("Layer 2");
				project.addLayerType(NonVisualLayerPrototype.flags("Hits" , 4 , List.of(
					new NonVisualLayerPrototype.FlagBit(0 , "head" , 0xff4040) ,
					new NonVisualLayerPrototype.FlagBit(1 , "body" , 0x40c0ff)
				)));
				project.nonVisualSchema().addTagType(new TagTypeDefinition("Grounded" , PayloadKind.NONE , false , 0 , 0 , null));
				project.createAnimation("Default Animation");
				project.createArtboard(100 , 100);
				return project;

			}).get());

		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();

		}
	
	}

	/**
	 * Pushes some code to the render thread.
	 * 
	 * @param code code to push to the render thread
	 * @return {@link cs.core.utils.threads.Await Await} for the task given.
	 */
	public Future<?> rendererPost(Runnable code) {
		
		return engine.renderer().post(code);
		
	}
	
	/**
	 * Pushes code to be invoked in the render thread, keyed by {@code renderKey}.
	 * 
	 * @param renderKey key to identify the code being invoked
	 * @param code code to invoke
	 */
	public void rendererPost(int renderKey , Runnable code) {
		
		engine.renderer().post(renderKey, code);
		
	}
	
	/**
	 * Returns whether the given key identifies an action found in the renderer's queue. This method returns <code>true</code> if a 
	 * previous call to {@link #rendererPost(int, Runnable)} was made with {@code key} as its {@code renderKey} parameter, and the code
	 * posted is not yet invoked.
	 * 
	 * @param key key to query in renderer 
	 * @return Whether {@code key} identifies some code posted to the renderer.
	 */
	public boolean isKeyInRenderer(int key) {
		
		return engine.renderer().isInQueue(key);
		
	}
	
	/**
	 * Creates an object in the render thread, returning a {@link cs.core.utils.threads.ConstructingAwait ConstructingAwait} who will 
	 * contain the object when it is finished.
	 * 
	 * @param <T> type of object to make 
	 * @param constructor code who produces an instance of {@code T}.
	 * @return {@code ConstructingAwait} of {@code T}.
	 */
	public <T> Future<T> rendererMake(Supplier<T> constructor) {
		
		return engine.renderer().make(constructor);
		
	}

	/**
	 * Toggles full screen mode of the application of and on.
	 */
	public void toggleFullscreen() {
		
		engine.toggleFullScreen();
		
	}
	
	/* UI ELEMENTS */
	
	/**
	 * Creates a UI element for creating a new project.
	 */
	public void startNewProject() {

		engine.startNewProject();
		
	}

	/**
	 * Creates a UI element for creating a new animation.
	 */
	public void startNewAnimation() {
		
		engine.startNewAnimation();
		
	}

	/**
	 * Creates a UI element for creating a new visual layer.
	 */
	public void startNewVisualLayer() {
		
		engine.startNewVisualLayer();
		
	}

	/**
	 * Creates a UI element for making a new nonvisual layer type.
	 */
	public void startNewLayerType() {

		engine.startNewLayerType();

	}

	/**
	 * Creates a UI element for making a new tile set.
	 */
	public void startNewTileSet() {

		engine.startNewTileSet();

	}

	/**
	 * Creates a UI element for renaming a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startRenameTileSet(TileSet tileSet) {

		engine.startRenameTileSet(tileSet);

	}

	/**
	 * Starts renaming a picker group of a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 * @param group one of its groups
	 */
	public void startRenameTileGroup(TileSet tileSet , TileGroup group) {

		engine.startRenameTileGroup(tileSet , group);

	}

	/**
	 * Opens the terrain editor for a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startTerrainEditor(TileSet tileSet) {

		engine.startTerrainEditor(tileSet);

	}

	/**
	 * Opens the Export Tile Set dialogue for a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startExportTileSet(TileSet tileSet) {

		engine.startExportTileSet(tileSet);

	}
	
	/**
	 * Creates a UI element for editing the named bits of a flags layer type.
	 *
	 * @param flags a flags layer type of the current project
	 */
	public void startEditFlagBits(NonVisualLayerPrototype flags) {

		engine.startEditFlagBits(flags);

	}

	/**
	 * Creates a UI element for making a new tag type.
	 */
	public void startNewTagType() {

		engine.startNewTagType();

	}

	/**
	 * Creates a UI element for making a new enumeration, or editing one.
	 *
	 * @param editing an enumeration to edit, or {@code null} to make a new one
	 */
	public void startEnumerationMenu(NVQEnumeration editing) {

		engine.startEnumerationMenu(editing);

	}

	/**
	 * Creates a UI element for creating a new artboard.
	 */
	public void startNewArtboard() {
		
		engine.startNewArtboard();
		
	}

	/**
	 * Creates a UI element for breaking the current artboard apart into many artboards.
	 */
	public void startBreakApart() {

		engine.startBreakApart();

	}

	/**
	 * Creates a UI element for renaming the current artboard.
	 */
	public void startRenameArtboard() {

		engine.startRenameArtboard();

	}

	/**
	 * Creates a UI element for renaming an animation.
	 *
	 * @param animation an animation of the current project
	 */
	public void startRenameAnimation(cs.csss.project.Animation animation) {

		engine.startRenameAnimation(animation);

	}

	/**
	 * Creates a UI element for editing controls.
	 */
	public void startEditingControls() {
		
		engine.startNewControlsEditor();
		
	}

	/**
	 * Creates a UI element for editing the settings of the checkered background.
	 */
	public void startCheckeredBackgroundSettings() {
		
		engine.startCheckeredBackgroundSettings();
		
	}
	
	/**
	 * Creates an UI element for setting the simulation frame rate for real time mode.
	 * <p>
	 * 	This is used for animations that want to tie their animation frame time to game updates. The simulation frame rate decides how many
	 * 	frames the application allows to happen. The greater the number, the more frames will be produced, so animation frames may need 
	 * 	greater amounds of frames.
	 * </p>
	 */
	public void startSetSimulationFrameRate() {
	
		engine.startSetSimulationFrameRate();
		
	}	
	
	/**
	 * Creates an UI element for uploading an item to the Steam Workshop.
	 */
	public void startSteamWorkshopItemUpload() {
		
		engine.startSteamWorkshopItemUpload();
		
	}
	
	/**
	 * Creates an UI element for updating an item on the Steam Workshop.
	 */
	public void startSteamWorkshopItemUpdate() {
		
		engine.startSteamWorkshopItemUpdateMenu();
		
	}
	
	/**
	 * Creates an UI element for setting the rank of a visual layer.
	 * 
	 * @param layer visual layer whose rank is being changed
	 */
	public void startMoveLayerRankEvent(VisualLayer layer) {
		
		engine.startMoveLayerRank(layer);
		
	}
	
	/**
	 * Creates an UI element for setting the index of a particular animation frame.
	 * 
	 * @param originalIndex the index of the frame to move
	 */
	public void startSetAnimationFramePosition(int originalIndex) {
		
		engine.startSetAnimationFramePosition(originalIndex);
		
	}
	
	/**
	 * Creates an UI element for exporting the current project.
	 */
	public void startExport() {
		
		engine.startExport();
		
	}

	/**
	 * Creates a UI for customizing the style of the UI.
	 */
	public void startUICustomizer() {
		
		engine.startUICustomizer();
		
	}
	
	/**
	 * Creates a UI for selecting a theme to set for the UI.
	 */
	public void startSelectUITheme() {
	
		engine.startSelectUITheme();
	
	}
	
	/**
	 * Creates a new input box for reordering control points on a bezier line.
	 * 
	 * @param artboard artboard the given line belongs to
	 * @param line the line whose control points are being reordered
	 * @param controlPointOriginalIndex the index of the control point to move somewhere else
	 */
	public void startReorderControlPoint(Artboard artboard , PointLine line , int controlPointOriginalIndex) {
		
		engine.startReorderControlPoint(artboard , line , controlPointOriginalIndex);
		
	}
	
	/**
	 * Creates an input box in which the user can provide some input.
	 * 
	 * @param title title of the input box
	 * @param description description text within the input box
	 * @param filter filter for what type of characters can be input in the input box 
	 * @param maxCharacters max number of characters that can be input in the box
	 * @param onAccept code invoked when accepted 
	 * @param onCancel code invoked when cancelled
	 */
	public void startDetailedInputBox(
		String title , 
		String description , 
		NkPluginFilter filter , 
		int maxCharacters , 
		Consumer<String> onAccept , 
		Runnable onCancel
	) {
		
		engine.startDetailedInputBox(title , description , filter , maxCharacters , onAccept , onCancel);
		
	}
	
	/**
	 * Creates a notification box which displays a message to the user.
	 * 
	 * @param title title for the notification box
	 * @param message message displayed in the box
	 * @param onOK code to invoke when the user presses OK
	 */
	public void startDetailedNotification(String title , String message , Runnable onOK) {
		
		engine.startNotification(title, message, onOK);
		
	}
	
	/**
	 * Returns the animation panel. 
	 * 
	 * @return The animation panel.
	 */
	public AnimationPanel animationPanel() {
				
		return animationPanel;
		
	}

	/**
	 * Returns the right hand side panel.
	 *
	 * @return The right hand side panel.
	 */
	public RHSPanel rightSidePanel() {

		return rightSidePanel;

	}

	/**
	 * Zooms and moves the camera so {@code artboard} just fits in the part of the canvas no panel covers: between the left and right side 
	 * panels, below the file panel, and above the animation panel if it is showing. If the panels leave no space, the camera is only 
	 * centered on {@code artboard}.
	 *
	 * @param artboard an artboard of the current project
	 */
	public void moveCameraToFit(Artboard artboard) {

		SCOrthographicCamera camera = engine.camera();
		int 
			left = leftSidePanel.rightX() , 
			right = rightSidePanel.leftX() , 
			top = FilePanel.HEIGHT , 
			bottom = slotPanelUI() != null ? panelSlot.topY() : engine.windowSize()[1];
		int width = right - left , height = bottom - top;

		if(width <= 0 || height <= 0) {

			project().moveCameraTo(artboard);
			return;

		}

		//world units per pixel are proportional to the zoom, so scaling the zoom by the wanted ratio over the current one fits the artboard
		float[] world = new float[2];
		float worldPerPixel = engine.screenToWorld(0 , 1 , world)[1];
		worldPerPixel = Math.abs(worldPerPixel - engine.screenToWorld(0 , 0 , world)[1]);
		float wanted = Math.max(artboard.width() / (float) width , artboard.height() / (float) height);
		camera.zoom(camera.zoom() * wanted / worldPerPixel);

		//moves the world point now at the middle of the space onto the artboard's middle
		float screenX = left + width / 2f , screenY = top + height / 2f;
		engine.screenToWorld(screenX , screenY , world);
		camera.translate(world[0] - artboard.midX() , world[1] - artboard.midY() , 0f);

	}
	
	/**
	 * Returns whether the cursor's coordinates are within the animation frame panel.
	 * 
	 * @return {@code true} if the cursor given by the coordinates is within the animation panel's frame slot.
	 */
	public boolean cursorHoveringAnimationFramePanel() {

		int[] frameCorner = animationPanel.topLeftPointOfAnimationFrameSlot();
		int[] frameDimensions = animationPanel.dimensionsOfAnimationFrameSlot();
		
		return isCursorInBounds(frameCorner[0] , frameCorner[1] , frameDimensions[0] , frameDimensions[1]);
		
	}
	
	private boolean isCursorInBounds(int boundLeftX , int boundTopY , int boundWidth , int boundHeight) {
		
		int[] cursor = engine.getCursorScreenCoords();
		int windowHeight = engine.windowSize()[1];
		//these two steps transform the cursor Y and the frame corner Y so that 0 would be the bottom of the window rather than the top. 
		boundTopY = windowHeight - boundTopY - boundHeight;
		cursor[1] = windowHeight - cursor[1];
				
		return boundLeftX <= cursor[0] && boundLeftX + boundWidth > cursor[0] && boundTopY <= cursor[1] && boundTopY + boundHeight > cursor[1];
				
	}
	
	/**
	 * Returns the max radius a brush can have.
	 * 
	 * @return Max radius a brush can have.
	 */
	public int maxBrushRadius() {
		
		return currentArtboard() != null ? (currentArtboard().height() / 2) - 1 : 999;
		
	}
	
	/**
	 * Toggles on or off the animation panel. The animation panel, the Tile Set Editor and the Level Tiles panel take the same place, so
	 * opening one closes the others.
	 */
	public void toggleAnimationPanel() {

		//it would force its own brush while a break apart group selects by brush
		if(!animationPanel.showing() && breakApartBrushTarget != null) return;

		if(!animationPanel.showing()) {

			//closing them first puts back the brush they replaced, which is the one to remember
			hideTileSetPanel();
			hideLevelTilesPanel();
			brushBeforePanel = currentBrush;

		}

		animationPanel.toggleShow();

		theAddFrameBrush.clearRejection();
		setBrushTo(animationPanel.showing() ? theAddFrameBrush : brushBeforePanel);

	}

	/**
	 * Toggles on or off the Tile Set Editor, which authors tile sets from artboards. It leaves the brush as it is.
	 */
	public void toggleTileSetPanel() {

		if(!tileSetPanel.showing()) {

			hideAnimationPanel();
			hideLevelTilesPanel();
			tileThumbnails.markStale();

		}

		tileSetPanel.toggleShow();

	}

	/**
	 * Closes the Tile Set Editor if it is open.
	 */
	public void hideTileSetPanel() {

		if(tileSetPanel != null && tileSetPanel.showing()) toggleTileSetPanel();

	}

	/**
	 * Returns whether the Tile Set Editor is showing.
	 *
	 * @return Whether the Tile Set Editor is showing.
	 */
	public boolean isTileSetPanelShowing() {

		//null while the editor is being constructed; the file panel's radio reads this when it is created, before the panel is
		return tileSetPanel != null && tileSetPanel.showing();

	}

	/**
	 * Toggles on or off the Level Tiles panel, which builds levels on artboards from loaded tile sets. While it is open, the Tiles brush is the
	 * only brush.
	 */
	public void toggleLevelTilesPanel() {

		//it would force its own brush while a break apart group selects by brush
		if(!levelTiles.panel().showing() && breakApartBrushTarget != null) return;

		if(!levelTiles.panel().showing()) {

			//closing them first puts back the brush they replaced, which is the one to remember
			hideAnimationPanel();
			hideTileSetPanel();
			brushBeforePanel = currentBrush;
			rendererPost(followLevelTiles);

		}

		levelTiles.panel().toggleShow();
		setBrushTo(levelTiles.panel().showing() ? theTilesBrush : brushBeforePanel);

	}

	/**
	 * Closes the Level Tiles panel if it is open.
	 */
	public void hideLevelTilesPanel() {

		if(levelTiles != null && levelTiles.panel().showing()) toggleLevelTilesPanel();

	}

	/**
	 * Returns whether the Level Tiles panel is showing.
	 *
	 * @return Whether the Level Tiles panel is showing.
	 */
	public boolean isLevelTilesShowing() {

		//null while the editor is being constructed, as for the Tile Set Editor
		return levelTiles != null && levelTiles.panel().showing();

	}

	/**
	 * Makes {@code artboard} the current artboard, for choosing one other than by clicking it with a brush that does so.
	 *
	 * @param artboard an artboard of the current project
	 */
	public void selectArtboard(Artboard artboard) {

		CSSSProject project = project();
		if(project == null || project.currentArtboard() == artboard) return;

		project.currentArtboard(artboard);
		//shapes and lines are placed in their artboard's pixels, so the active ones only make sense on the artboard they belong to
		activeLine = null;
		activeShape = null;
		objectToReveal = null;

	}
	
	/**
	 * Closes the animation panel if it is open.
	 */
	public void hideAnimationPanel() {
		
		if(animationPanel != null && animationPanel.showing()) toggleAnimationPanel();
		
	}

	/**
	 * Returns the current UI theme, or {@code null} if Nuklear's default style is in use.
	 *
	 * @return The current theme, or {@code null}.
	 */
	public UITheme currentTheme() {

		return engine.currentTheme();

	}

	/**
	 * Returns whether the animation panel is showing.
	 * 
	 * @return Whether the animation panel is showing.
	 */
	public boolean isAnimationPanelShowing() {
		
		//null while the editor is being constructed; the file panel's checkbox reads this when it is created, before the animation panel is
		return animationPanel != null && animationPanel.showing();
		
	}
	
	/**
	 * Returns whether the given animation is the current animation.
	 * 
	 * @param animation an animation
	 * @return {@code true} if the current animation is {@code animation}.
	 */
	public boolean isCurrentAnimation(Animation animation) {
		
		CSSSProject project = engine.currentProject();
		return project != null && project.currentAnimation() == animation;
		
	}
	
	/**
	 * Returns whether the Steam API was initialized.
	 * 
	 * @return Whether the Steam API was initialized.
	 */
	public boolean isSteamInitialized() {
		
		return engine.isSteamInitialized();
		
	}
	
	/**
	 * Creates a name for an artboard to display in UIs.
	 * 
	 * @param artboard an artboard
	 * @return A string containing the name of the artboard and some other contents depending on the nature of the artboard.
	 */
	public String getArtboardUIName(Artboard artboard) {
		
		if(project().isCopy(artboard)) return "Artboard " + artboard.name + " Alias";
		else return "Artboard " + artboard.name;
		
	}
	
	private Artboard setCurrentArtboard(float[] cursor) {
		
		//grant that the cursor is in a valid position
		
		CSSSProject project = project();
		if(project == null) return null;
		
		Artboard oldCurrent = project.currentArtboard();
		
		project.setCurrentArtboardByMouse(cursor[0] , cursor[1]);
		
		Artboard current = project.currentArtboard();
		
		//shapes and lines are placed in their artboard's pixels, so the active ones only make sense on the artboard they belong to
		if(current != oldCurrent) {

			activeLine = null;
			activeShape = null;
			objectToReveal = null;

		}
		
		if(project.freemoveMode()) {
			
			boolean sameAnimation = false;
			
			for(Iterator<Animation> animations = project.animations() ; animations.hasNext() ; ) { 
				
				Animation x = animations.next();
				
				if(x.hasArtboard(oldCurrent) && x.hasArtboard(current)) { 
					
					sameAnimation = true;
					break;
										
				}
				
			}			
			
			if(current == oldCurrent || sameAnimation) {
				
				project.currentArtboard(null);
				current = null;
				
			}
		
		}
		
		return current;
		
	}
	
	/**
	 * Instructs the engine to begin shut down.
	 */
	public void exit() {
		
		engine.exit();
		
	}
	
	/**
	 * Saves the project to disk.
	 */
	public void saveProject() {
		
		engine.saveProject();
		
	}
	
	/**
	 * Starts saving the project as a new file.
	 */
	public void startProjectSaveAs() {
		
		engine.startProjectSaveAs();
		
	}

	/**
	 * Starts loading a project from disk.
	 */
	public void startLoadProject() {
		
		engine.startLoadProject();
		
	}

	/**
	 * Gets and returns the world coordinates of the cursor.
	 * 
	 * @return World coordinates of the cursor.
	 */
	public float[] cursorCoords() {
		
		return engine.getCursorWorldCoords();
		
	}
	
	/**
	 * Returns the current palette of the current artboard, that is, the palette used for coloring the current layer.
	 * 
	 * @return Palette for the current artboard, or {@code null} if it cannot be retrieved.
	 */
	public ArtboardPalette currentPalette() {
		
		CSSSProject project = project();
		if(project == null) return null;
		return project.currentPalette();
		
	}
	
	/**
	 * Returns whether the cursor is in a state such that it actually can be used. This can be used in brush {@code update} methods to make
	 * sure it is actually OK to use the brush.
	 * 
	 * @return {@code true} if the conditions are met to use a brush.
	 */
	public boolean cursorInBoundsForBrush() {
		
		//the resize triangles sit over the canvas beside their panels, and a press there is for the resizer
		return !engine.wasMousePressedOverUI() && !engine.isCursorHoveringUI() && !panelSlot.engaged() && !leftSidePanel.resizerEngaged();

	}

	/**
	 * Updates the panel resizers: the color panel's right edge, and the top edge of the panel showing in the panel slot, if any, with its
	 * right edge while the inspector is minimized. They drag their edges and draw the resize triangles. Called after Nuklear renders, so the triangles are drawn over the UI.
	 *
	 * @param context the Nuklear context
	 */
	@RenderThreadOnly public void updateResizers(NkContext context) {

		/*
		 * The color panel's right edge and the slot's top edge meet near the color panel's bottom right corner, where one press would grab
		 * both. A drag under way keeps its edge; otherwise the color panel's edge wins.
		 */
		leftSidePanel.updateResizer(context , rightSidePanel.leftX() , panelSlot.dragging());
		panelSlot.update(context , leftSidePanel.resizerEngaged() ? null : slotPanelUI());

	}

	//the user interface of the panel showing in the panel slot, or null if none is
	private SCUI slotPanelUI() {

		if(animationPanel.showing()) return animationPanel.ui();
		if(tileSetPanel.showing()) return tileSetPanel.ui();
		if(levelTiles.panel().showing()) return levelTiles.panel().ui();
		return null;

	}
	
	/**
	 * Returns the camera of the program.
	 * 
	 * @return Camera of the progrma.
	 */
	public SCOrthographicCamera camera() {
		
		return engine.camera();
		
	}

	/**
	 * Converts a point from screen space to world space through the camera, storing the world x coordinate in {@code destination[0]} and
	 * the world y coordinate in {@code destination[1]}.
	 *
	 * @param screenX x coordinate in screen space
	 * @param screenY y coordinate in screen space
	 * @param destination array of at least two floats to store the result in
	 * @return {@code destination}.
	 */
	public float[] screenToWorld(float screenX , float screenY , float[] destination) {

		return engine.screenToWorld(screenX , screenY , destination);

	}
	
	/**
	 * Swaps the current framebuffer.
	 */
	public void swapBuffers() {
		
		engine.windowSwapBuffers();
		
	}
	
	/**
	 * Resets the viewport and clear color to their defaults.
	 */
	public void resetViewport() {
		
		engine.resetViewport();
		
	}

	/**
	 * Starts a new menu to select and run an artboard script on the current artboard. The event the script makes is pushed. Scripts don't
	 * run while a nonvisual layer is active, because nonvisual data follows the NVQ specification and scripts aren't given ways to edit it.
	 */
	public void startRunArtboardScript() {

		if(currentArtboard() == null || refuseScriptsOnNonvisualLayers()) return;
		engine.startSelectScriptMenu(ScriptType.ARTBOARD.associatedFolderName , file -> jython.runArtboardScript(this , file));

	}

	/**
	 * Starts a new menu to select and run a project script on the current project. The event the script makes is pushed. Like artboard
	 * scripts, project scripts don't run while a nonvisual layer is active.
	 */
	public void startRunProjectScript() {

		if(project() == null || refuseScriptsOnNonvisualLayers()) return;
		engine.startSelectScriptMenu(ScriptType.PROJECT.associatedFolderName , file -> jython.runProjectScript(this , file));

	}

	/*
	 * Tells the user scripts can't run now and returns true if a nonvisual layer is active.
	 */
	private boolean refuseScriptsOnNonvisualLayers() {

		if(!nonVisualLayerActive()) return false;
		engine.newNotificationBox("Scripts Unavailable" , "Scripts can't run while a nonvisual layer is active.");
		return true;

	}

	/**
	 * Makes the script brush from the brush script in {@code file}, replacing the previous script brush, and makes it the current brush. If
	 * the script can't make a brush, the reason is shown and no script brush is chosen. A Workshop script the user hasn't agreed to run is
	 * made only once they agree.
	 *
	 * @param file a brush script
	 */
	public void chooseScriptBrush(File file) {

		engine.confirmWorkshopScript(file , () -> {

			makeScriptBrush(file);
			if(theScriptBrush != null) setBrushTo(theScriptBrush);

		});

	}

	private void makeScriptBrush(File file) {

		CSSSBrush previous = theScriptBrush;
		theScriptBrush = jython.brush(file);
		scriptBrushFileName = theScriptBrush != null ? file.getName() : null;
		if(previous != theScriptBrush) CSSSBrush.forget(previous);
		//the old brush stays current until another is picked, so don't leave it in use
		if(currentBrush == previous && previous != null) setBrushTo(theScriptBrush != null ? theScriptBrush : thePencilBrush);

	}

	/**
	 * Returns the file name of the script the script brush was made from, or {@code null} if none was chosen.
	 *
	 * @return File name of a script, or {@code null}.
	 */
	public String scriptBrushFileName() {

		return scriptBrushFileName;

	}

	/**
	 * Creates a UI menu for creating a new script.
	 */
	public void startCreateNewScript() {

		engine.startCreateNewScript();

	}

	void startScriptArgumentInput(String scriptName, Optional<String> dialogueText , Consumer<String> onFinish) {

		engine.startScriptArgumentInput(scriptName, dialogueText, onFinish);

	}

	/**
	 * Returns the executor that runs this editor's scripts.
	 *
	 * @return The script executor.
	 */
	public JythonScriptExecutor scripts() {

		return jython;

	}

	/*
	 * Reports an error the script brush raised and marks it failed, so the next update puts the pencil back instead of raising every frame.
	 */
	private void scriptBrushRaised(Exception error) {

		ScriptErrors.report(scriptBrushFileName != null ? scriptBrushFileName : "Script Brush" , error);
		scriptBrushFailed = true;

	}

	/*
	 * Shows the errors scripts raised since the last update. Called from update, on the main thread, because notifications are UI.
	 */
	private void showScriptErrors() {

		if(scriptBrushFailed) {

			scriptBrushFailed = false;
			if(currentBrush == theScriptBrush) setBrushTo(thePencilBrush);

		}

		ScriptErrors.drain((scriptName , message) -> engine.startNotification("Script Error: " + scriptName , message , null));

	}

	/* DEBUG */
	
	/**
	 * Toggles real time mode on or off
	 * 
	 * @throws DebugDisabledException if the application is not in debug mode.
	 */
	public void toggleRealtime() throws DebugDisabledException {
		
		if(!Engine.isDebug()) throw new DebugDisabledException(this);
		
		engine.realtimeMode(!engine.realtimeMode());
		
	}

	/**
	 * Returns whether color inputs are as hex or decimal 
	 *  
	 * @return Whether color inputs are as hex or decimal.
	 */
	public boolean colorInputsAreHex() {
		
		return colorInputsAreHex;
		
	}
	
	/**
	 * Toggles the state of whethers color inputs are as hex or decimal.
	 */
	public void toggleColorInputsAreHex() {
		
		colorInputsAreHex = !colorInputsAreHex; 
		
	}
	
	/**
	 * Gets the current pallete and returns its contents as a list. However, if no palette is active for any reason, <code>null</code> is returned.
	 * 
	 * @return A {@link List} containing the colors stored in the current palette, or <code>null</code> if none is active.
	 */
	public List<ColorPixel> currentPaletteColorsAsList() {
		
		CSSSProject project = engine.currentProject();
		if(project != null) {
			
			ArtboardPalette currentPalette = project.currentPalette();
			if(currentPalette != null) return currentPalette.getColorsAsList(15);
			
		}
		
		return null;
		
	}

	/**
	 * Returns whether a palette cell was picked more recently than a color, see {@link #usingPaletteCell()}.
	 *
	 * @return Whether a palette cell was picked last.
	 */
	public boolean referencingPaletteDirectly() {

		return referencingPaletteDirectly;

	}

	/**
	 * Returns whether the palette editor is open.
	 *
	 * @return Whether the palette editor is open.
	 */
	public boolean paletteEditing() {

		CSSSProject project = project();
		return project != null && project.paletteEditing();

	}

	/**
	 * Opens or closes the palette editor, which shows the shown palette in the scene to be drawn on, to the left of the artboards. The
	 * artboards stay visible so their art can be selected and copied into the palette, but they can't be edited. The camera goes back to
	 * where it was when the editor closes, and to where it was in the editor when it opens again unless the canvas moved.
	 */
	public void togglePaletteEditor() {

		CSSSProject project = project();
		if(project == null) return;

		boolean editing = !project.paletteEditing();
		cancelSelectAreaBrush();
		cancelTextNotePlacer();
		activeLine = null;
		activeShape = null;
		objectToReveal = null;

		SCOrthographicCamera camera = engine.camera();
		if(editing) {

			hideAnimationPanel();
			hideTileSetPanel();
			hideLevelTilesPanel();
			viewBeforePaletteEditor.set(camera.viewTranslation());
			zoomBeforePaletteEditor = camera.zoom();

		} else {

			paletteEditorView.set(camera.viewTranslation());
			paletteEditorZoom = camera.zoom();
			paletteEditorViewSaved = true;
			paletteEditorViewProject = project;
			PaletteArtboard canvas = project.paletteSet().shown().canvas();
			paletteEditorCanvasX = canvas.leftX();
			paletteEditorCanvasY = canvas.bottomY();

		}

		try {

			rendererPost(() -> project.paletteEditing(editing)).get();

		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();

		}

		if(editing) {

			//opening places the canvas beside the artboards, so the saved view is only kept if the canvas didn't move since
			PaletteArtboard canvas = project.paletteSet().shown().canvas();
			boolean canvasStayed = canvas.leftX() == paletteEditorCanvasX && canvas.bottomY() == paletteEditorCanvasY;
			if(paletteEditorViewSaved && paletteEditorViewProject == project && canvasStayed) {

				camera.viewTranslation().set(paletteEditorView);
				camera.zoom(paletteEditorZoom);

			} else project.moveCameraTo(project.paletteSet().shown().canvas());

		} else {

			camera.viewTranslation().set(viewBeforePaletteEditor);
			camera.zoom(zoomBeforePaletteEditor);

		}

		//the editor allows only some brushes, and outside it the subregion brush can't be used
		if(!brushAllowed(currentBrush)) currentBrush = thePencilBrush;

	}

	/**
	 * Returns whether the current artboard's active layer is a nonvisual layer, whose values are painted instead of colors.
	 *
	 * @return Whether a nonvisual layer is active.
	 */
	public boolean nonVisualLayerActive() {

		CSSSProject project = project();
		Artboard current = project != null ? project.currentArtboard() : null;
		return current != null && !current.isActiveLayerVisual();

	}

	/**
	 * Returns whether {@code brush} can be chosen now: the subregion brush only in the palette editor, in the palette editor only the
	 * brushes that edit colors of an image, and on a nonvisual layer only the brushes that paint, erase, fill, pick or copy values.
	 *
	 * @param brush a brush
	 * @return Whether {@code brush} can be chosen.
	 */
	public boolean brushAllowed(CSSSBrush brush) {

		//it edits only the break apart menu, so any layer or palette mode allows it, but only while the menu is using it
		if(brush == theSelectSelectorBrush) return breakApartBrushTarget != null;

		if(!paletteEditing()) {

			if(brush == theSubregionBrush) return false;
			//values are painted, erased, filled, picked and copied; shapes, lines, scripts and recoloring only make sense for colors
			if(nonVisualLayerActive()) return
				brush == thePencilBrush ||
				brush == theEraserBrush ||
				brush == theEyeDropper ||
				brush == theFloodFill ||
				brush == theSelectAreaBrush ||
				brush == theArtboardSelector ||
				brush == theAddFrameBrush ||
				brush == theTilesBrush ||
				brush == theSetOriginBrush;

			return true;

		}

		return
			brush == thePencilBrush ||
			brush == theEraserBrush ||
			brush == theEyeDropper ||
			brush == theFloodFill ||
			brush == theReplaceAllBrush ||
			brush == theSelectAreaBrush ||
			brush == theSubregionBrush;

	}

	/**
	 * Makes cells of the palette follow the cursor with the select area brush until a left click pastes them into the artboard under the
	 * cursor, keeping their cells. The cells replace the contents of the clipboard.
	 *
	 * @param lookups grid of cells indexed {@code [row][column]} from the bottom left, {@code null} where nothing is pasted
	 * @param colors the colors of the cells, for pasting into the palette editor
	 */
	public void stampPaletteCells(LookupPixel[][] lookups , ColorPixel[][] colors) {

		CSSSProject project = project();
		if(project == null) return;
		clipboard.setCells(lookups , colors , project.visualPalette());
		if(animationPanel.showing()) toggleAnimationPanel();
		hideLevelTilesPanel();
		setBrushTo(theSelectAreaBrush);
		theSelectAreaBrush.floatClipboard();

	}

	/**
	 * Outlines {@code subregion} in the palette editor for the next frame, for a row of a panel that is hovered. Call every frame the row
	 * is hovered.
	 *
	 * @param subregion a subregion of the current project
	 */
	public void hoveredSubregion(Subregion subregion) {

		hoveredSubregion = subregion;

	}

	private void updateSubregionOverlay() {

		outlinedSubregion = hoveredSubregion;
		hoveredSubregion = null;
		if(paletteEditing()) pushNanoRenderCallback(drawSubregions);
		//the origin of the current artboard shows while it is being placed or the inspector's Origin section is open
		if(currentBrush == theSetOriginBrush || originShownThisFrame) pushNanoRenderCallback(drawOrigin);
		originShownThisFrame = false;
		nvqOverlay.endFrame();

	}

	/**
	 * Shows the current artboard's origin on the canvas this frame. The RHS panel calls this while its Origin section is open.
	 */
	public void showOrigin() {

		originShownThisFrame = true;

	}

	/**
	 * Draws a crosshair on the current artboard's origin, with a ring around it, kept a constant size on screen.
	 */
	private void drawOrigin(SCNanoVGFrame frame) {

		CSSSProject project = project();
		Artboard artboard = project != null ? project.currentArtboard() : null;
		if(artboard == null || project.paletteEditing()) return;

		float x = artboard.leftX() + (float) (artboard.frameData().originX() / 16777216.0);
		float y = artboard.bottomY() + (float) (artboard.frameData().originY() / 16777216.0);
		//world units per screen pixel, so the marker reads the same at every zoom
		float left = engine.screenToWorld(0 , 0 , originScreenToWorld)[0];
		float unit = Math.abs(engine.screenToWorld(1 , 0 , originScreenToWorld)[0] - left);
		float arm = 8 * unit , ring = 4 * unit;
		for(int pass = 0 ; pass < 2 ; pass++) {

			//a dark outline under a light marker shows on any art
			int color = pass == 0 ? 0x000000e0 : 0xffff40ff;
			//stroke widths are screen pixels already; only points and radii are converted from world space
			float width = pass == 0 ? 3f : 1.5f;
			frame.newPath().moveTo(x - arm , y).lineTo(x + arm , y).moveTo(x , y - arm).lineTo(x , y + arm).strokeColor(color).strokeWidth(width).stroke().closePath();
			frame.newPath().circle(x , y , ring).strokeColor(color).strokeWidth(width).stroke().closePath();

		}

	}

	//colors subregions are outlined in, one after another, as RRGGBBAA
	private static final int[] SUBREGION_COLORS = {0xff5050ff , 0x50d050ff , 0x5090ffff , 0xffc040ff , 0xd060ffff , 0x40e0e0ff};

	/*
	 * Outlines every subregion of the palette being edited, the hovered one in cyan, and dims everything outside the soloed one. Run by
	 * NanoVG on the render thread.
	 */
	private void drawSubregions(SCNanoVGFrame frame) {

		CSSSProject project = project();
		if(project == null || !project.paletteEditing()) return;
		PaletteSet set = project.paletteSet();
		PaletteArtboard canvas = set.shown().canvas();

		Subregion solo = set.solo();
		if(solo != null) {

			float left = canvas.artboardXToWorldX(0) , bottom = canvas.artboardYToWorldY(0);
			float soloLeft = canvas.artboardXToWorldX(solo.leftX()) , soloBottom = canvas.artboardYToWorldY(solo.bottomY());
			float soloRight = soloLeft + solo.width() , soloTop = soloBottom + solo.height();
			float right = left + canvas.width() , top = bottom + canvas.height();
			int dim = 0x000000a0;
			frame.newPath().rectangle(left , bottom , canvas.width() , soloBottom - bottom).fillColor(dim).fill().closePath();
			frame.newPath().rectangle(left , soloTop , canvas.width() , top - soloTop).fillColor(dim).fill().closePath();
			frame.newPath().rectangle(left , soloBottom , soloLeft - left , solo.height()).fillColor(dim).fill().closePath();
			frame.newPath().rectangle(soloRight , soloBottom , right - soloRight , solo.height()).fillColor(dim).fill().closePath();

		}

		int i = 0;
		for(Subregion region : set.subregions()) {

			int color = SUBREGION_COLORS[i++ % SUBREGION_COLORS.length];
			frame
				.newPath()
				.rectangle(canvas.artboardXToWorldX(region.leftX()) , canvas.artboardYToWorldY(region.bottomY()) , region.width() , region.height())
				.strokeColor(color)
				.stroke()
				.closePath();

		}

		Subregion hovered = outlinedSubregion;
		if(hovered != null) outlineBox(frame , canvas , hovered.leftX() , hovered.bottomY() , hovered.leftX() + hovered.width() , hovered.bottomY() + hovered.height() , 0x00ffffff);

	}

	/**
	 * Returns the dimensions of the window.
	 *  
	 * @return Dimensions of the window.
	 */
	public int[] windowDimensions() {
		
		return engine.windowSize();
		
	}

	/**
	 * Writes the window's width and height into {@code destination}, without allocating.
	 *
	 * @param destination array of at least two elements
	 */
	public void windowDimensions(int[] destination) {

		engine.windowSize(destination);

	}
	
	/**
	 * Pushes the given code to be invoked when rendering. 
	 * 
	 * @param callback code to invoke
	 * @throws NullPointerException if {@code callback} is <code>null</code>.
	 */
	public void pushNanoRenderCallback(Consumer<SCNanoVGFrame> callback) {
		
		nanoVGRenderCallbacks.push(Objects.requireNonNull(callback));
		
	}
	
	/**
	 * Pushes a {@link DetachShapeEvent}, which leaves the pixels {@code shape} drew in its layer and removes the shape.
	 *
	 * @param artboard the artboard owning {@code shape}
	 * @param shape shape to detach
	 */
	public void pushDetachShapeEvent(Artboard artboard , Shape shape) {

		eventPush(new DetachShapeEvent(artboard , shape , this));

	}

	/**
	 * Outlines {@code object} on the canvas for the next frame, for a row of the RHS panel that is hovered. Call every frame the row is
	 * hovered.
	 *
	 * @param object a shape or line
	 * @param artboard the artboard owning {@code object}
	 */
	public void hoveredObject(LiveObject object , Artboard artboard) {

		hoveredObjectArtboard = artboard;
		hoveredObject = object;

	}

	/**
	 * Asks the RHS panel to show the row of {@code object}, a shape or line picked on the canvas.
	 *
	 * @param object a shape or line, or {@code null}
	 */
	public void revealObject(LiveObject object) {

		objectToReveal = object;

	}

	/**
	 * Returns the shape or line the RHS panel should show the row of, or {@code null}.
	 *
	 * @return An object to reveal, or {@code null}.
	 */
	public LiveObject objectToReveal() {

		return objectToReveal;

	}

	/*
	 * Outlines the hovered object: a shape's box, or a line's pixels with its endpoints and control points. Run by NanoVG on the render
	 * thread.
	 */
	private void outlineHoveredObject(SCNanoVGFrame frame) {

		LiveObject object = outlinedObject;
		Artboard artboard = outlinedObjectArtboard;
		if(object == null || artboard == null) return;

		int color = 0x00ffffff;
		if(object instanceof Shape asShape) outlineBox(frame , artboard , asShape.leftX() , asShape.bottomY() , asShape.rightX() , asShape.topY() , color);
		else if(object instanceof Line asLine) {

			LivePixels pixels = asLine.pixels();
			if(!pixels.isEmpty()) outlineBox(frame , artboard , pixels.minX() , pixels.minY() , pixels.maxX() + 1 , pixels.maxY() + 1 , color);
			outlineBox(frame , artboard , asLine.endpoint1X() , asLine.endpoint1Y() , asLine.endpoint1X() + 1 , asLine.endpoint1Y() + 1 , color);
			outlineBox(frame , artboard , asLine.endpoint2X() , asLine.endpoint2Y() , asLine.endpoint2X() + 1 , asLine.endpoint2Y() + 1 , color);
			if(asLine instanceof PointLine asPoints) for(int i = 0 ; i < asPoints.numberControlPoints() ; i++) {

				Vector2f point = asPoints.controlPoint(i);
				int x = (int) point.x , y = (int) point.y;
				outlineBox(frame , artboard , x , y , x + 1 , y + 1 , color);

			}

		}

	}

	//strokes the box between the given artboard pixel indices, right and top exclusive, one pixel outside it
	private static void outlineBox(SCNanoVGFrame frame , Artboard artboard , int left , int bottom , int right , int top , int color) {

		float worldLeft = artboard.artboardXToWorldX(left) - 1 , worldBottom = artboard.artboardYToWorldY(bottom) - 1;
		frame
			.newPath()
			.rectangle(worldLeft , worldBottom , right - left + 2 , top - bottom + 2)
			.strokeColor(color)
			.stroke()
			.closePath();

	}
	
	/**
	 * Returns the active shape.
	 * 
	 * @return The active shape.
	 */
	public Shape activeShape() {
		
		return activeShape;
		
	}

	/**
	 * Sets the acive shape.
	 *  
	 * @param activeShape new active shape
	 */
	public void activeShape(Shape activeShape) {
		
		this.activeShape = activeShape;
		
	}

	/**
	 * Returns the active line.
	 * 
	 * @return Active line.
	 */
	public Line activeLine() {
		
		return activeLine;
		
	}

	/**
	 * Sets the active line.
	 * 
	 * @param activeLine new active line
	 */
	public void activeLine(Line activeLine) {
		
		this.activeLine = activeLine;
		
	}

	/**
	 * Returns the bounder for the active shape.
	 * 
	 * @return Bounder for the active shape.
	 */
	public ActiveItemBounder activeShapeBounder() {
		
		return activeShapeBounder;
		
	}
	
	public ActiveItemBounder activeLineBounder() {
		
		return activeLineBounder;
		
	}
	
	/**
	 * Draws a nano box on the active shape.
	 * 
	 * @param frame the nano frame to render on
	 * @throws NullPointerException if {@code frame} is <code>null</code>.
	 */
	public void boxOnActiveShape(SCNanoVGFrame frame) {
		
		Objects.requireNonNull(frame);
		
		Shape shape = activeShape;
		Artboard current = currentArtboard();
		if(shape == null || current == null) return;

		//one pixel outside the shape's box
		activeShapeBounder.set(
			current.artboardXToWorldX(shape.leftX()) - 1 ,
			current.artboardYToWorldY(shape.bottomY()) - 1 ,
			shape.shapeWidth() + 2 ,
			shape.shapeHeight() + 2
		);

		activeShapeBounder.castToInts();
		activeShapeBounder.render(frame);
		
	}
	
	/**
	 * Draws a box over the active line if possible.
	 * 
	 * @param frame the nano frame to render with
	 */
	public void boxOnActiveLine(SCNanoVGFrame frame) {
		
		Objects.requireNonNull(frame);
		
		if(activeLine == null) return;
		
		Artboard current = currentArtboard();
		if(current == null) return;

		LivePixels pixels = activeLine.pixels();
		if(pixels.isEmpty()) return;

		int minX = (int) current.artboardXToWorldX(pixels.minX());
		int minY = (int) current.artboardYToWorldY(pixels.minY());
		int maxX = (int) current.artboardXToWorldX(pixels.maxX() + 1);
		int maxY = (int) current.artboardYToWorldY(pixels.maxY() + 1);
		
		activeLineBounder.set(minX - 1, minY - 1, maxX - minX + 2, maxY - minY + 2);
		activeLineBounder.render(frame);
		
	}
	
	@Override public void shutDown() {

		//a headless editor, made for the command line mode, has no panels
		if(animationPanel != null) {

			animationPanel.shutDown();
			tileSetPanel.shutDown();
			levelTiles.shutDown();
			leftSidePanel.shutDown();
			rightSidePanel.shutDown();

		}

		undos.shutDown(engine.renderer());
		redos.shutDown(engine.renderer());
		//after the stacks, since script events shut down there may call into their scripts
		jython.shutDown();

	}

	@Override public boolean isFreed() {

		return animationPanel != null ? animationPanel.isFreed() : jython.isFreed();

	}
	
}
