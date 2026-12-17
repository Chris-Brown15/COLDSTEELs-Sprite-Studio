package cs.csss.editor.ui;

import static cs.csss.ui.utils.UIUtils.asByte;
import static cs.csss.ui.utils.UIUtils.toByte;
import static cs.csss.ui.utils.UIUtils.toMenuSymbol;
import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.NK_EDIT_ACTIVE;
import static org.lwjgl.nuklear.Nuklear.NK_EDIT_FIELD;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_BORDER;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_NO_SCROLLBAR;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_TITLE;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_edit_string;
import static org.lwjgl.nuklear.Nuklear.nk_fill_rect;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin_titled;
import static org.lwjgl.nuklear.Nuklear.nk_group_end;
import static org.lwjgl.nuklear.Nuklear.nk_group_get_scroll;
import static org.lwjgl.nuklear.Nuklear.nk_group_set_scroll;
import static org.lwjgl.nuklear.Nuklear.nk_image;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_static;
import static org.lwjgl.nuklear.Nuklear.nk_list_view_begin;
import static org.lwjgl.nuklear.Nuklear.nk_list_view_end;
import static org.lwjgl.nuklear.Nuklear.nk_propertyd;
import static org.lwjgl.nuklear.Nuklear.nk_propertyf;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_radio_text;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_symbol_text;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_slider_float;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_circle;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_curve;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_line;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap_colored;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_mouse_clicked;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memCallocInt;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.TEXT_MIDDLE;
import static sc.core.ui.SCUIConstants.TEXT_RIGHT;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_ICONIFYABLE;
import static sc.core.ui.SCUIConstants.UI_TITLED;
import static sc.core.ui.SCUIConstants.UI_UNSCROLLABLE;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkCommandBuffer;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkListView;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.editor.LiveObject;
import cs.csss.editor.event.AddPaletteEvent;
import cs.csss.editor.event.AddTagEvent;
import cs.csss.editor.event.DeepCopyArtboardEvent;
import cs.csss.editor.event.DeleteControlPointEvent;
import cs.csss.editor.event.DeleteLineEvent;
import cs.csss.editor.event.DeleteShapeEvent;
import cs.csss.editor.event.EditSubregionEvent;
import cs.csss.editor.event.HideLayerEvent;
import cs.csss.editor.event.HideTextNoteEvent;
import cs.csss.editor.event.RemoveArtboardEvent;
import cs.csss.editor.event.RemovePaletteEvent;
import cs.csss.editor.event.RemoveSubregionEvent;
import cs.csss.editor.event.RemoveTagEvent;
import cs.csss.editor.event.RemoveTextNoteEvent;
import cs.csss.editor.event.RenamePaletteEvent;
import cs.csss.editor.event.SetOriginEvent;
import cs.csss.editor.event.SwitchToNonVisualLayerEvent;
import cs.csss.editor.event.SwitchToVisualLayerEvent;
import cs.csss.editor.event.DeleteTileSetEvent;
import cs.csss.editor.event.TransformArtboardEvent;
import cs.csss.editor.line.BezierLine;
import cs.csss.editor.line.CurveLine;
import cs.csss.editor.line.Line;
import cs.csss.editor.line.PointLine;
import cs.csss.editor.shape.Ellipse;
import cs.csss.editor.shape.Rectangle;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.ArtboardTransform;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;
import cs.csss.project.TextNote;
import cs.csss.project.TileSet;
import cs.csss.project.VisualLayerPrototype;
import cs.csss.project.nvq.FrameData;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.TagTypeDefinition;
import cs.csss.ui.menus.ChooseColorDialogue;
import cs.csss.ui.menus.ConfirmationBox;
import cs.csss.ui.menus.NotificationBox;
import cs.csss.ui.utils.NVQWidgets;
import cs.csss.ui.utils.UIUtils;
import net.steelsoftworks.nvq.Raw;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;
import sc.core.ui.ext.tabbed_panel.SCETab;
import sc.core.ui.ext.tabbed_panel.SCETabbedUserInterface;

/**
 * Class for the right hand side panel, two windows in a column. The top holds a tree of the project's objects, and the bottom an inspector
 * with the details and operations of whichever object was selected in the tree. While the palette editor is open nothing in the tree is
 * in the scene, so the tree is hidden and the inspector fills the column, showing the project's palettes and their subregions.
 *
 * <p>
 * 	The tree is a window of tabs on several rows: Animations, Tile Sets, Visual Layers, Nonvisual Layers (layer types, tag types and
 * 	enumerations, each a drop down with a button to add), Artboards and Text Notes. A filter field above them filters the shown tab by
 * 	name, and the tabs other than Visual Layers and Nonvisual Layers start with an Add button.
 * </p>
 *
 * <p>
 * 	Projects can have thousands of artboards, so every row of the tree has the same height and only the rows scrolled into view are laid
 * 	out (Nuklear's list view). Rows aren't stored: the shown tab's rows are walked to find what each visible row shows. The artboards
 * 	matching the filter are kept in a list that is only rebuilt when artboards are added or removed or the filter changes, and the other
 * 	tabs are small lists refilled every frame without allocating. Artboard rows have thumbnails, which a {@link ThumbnailCache} keeps
 * 	for only the artboards in view.
 * </p>
 *
 * <p>
 * 	Laying out the tree allocates nothing on the heap: labels are built in one reused {@link StringBuilder}, which LWJGL encodes onto the
 * 	memory stack. The inspector still allocates a little for the selected object, mostly in the lambdas of the layer, shape and line
 * 	sections.
 * </p>
 */
public class RHSPanel {

	private static final int
		ROW_HEIGHT = 36 ,
		THUMBNAIL_SIZE = 32 ,
		INSPECTOR_THUMBNAIL_SIZE = 64 ,
		//pixels each tree or inspector level is indented by
		INDENT = 16 ,
		//rows of the shapes and lines list, and the symbol and swatch at the start of each
		OBJECT_ROW_HEIGHT = 24 ,
		OBJECT_ICON_SIZE = 18 ,
		FILTER_ROW_HEIGHT = 30 ,
		ADD_ROW_HEIGHT = 30 ,
		ADD_BUTTON_WIDTH = 70 ,
		MAX_FILTER_LENGTH = 64 ,
		OPTION_TEXT = TEXT_LEFT|TEXT_CENTERED ,
		//the tabs of the tree, in order
		ANIMATIONS = 0 ,
		TILE_SETS = 1 ,
		VISUAL_LAYERS = 2 ,
		NONVISUAL_LAYERS = 3 ,
		ARTBOARDS = 4 ,
		TEXT_NOTES = 5;

	//top of the column, its share of the window's height, and the share of the column the tree's window takes
	private static final int TOP = 77;
	private static final float COLUMN_SHARE = 0.90f , TREE_SHARE = 0.45f;

	/*
	 * Whether the tree's window was laid out since updateWindows last looked, which it isn't while minimized (STEEL's minimized() never turns
	 * true), and whether it was expanded then. While it is minimized the inspector moves up under its title bar.
	 */
	private boolean treeLaidOut = false , treeExpanded = true;

	//the same for the inspector's window, read by the panel slot, which may widen into the column while the inspector is minimized
	private boolean inspectorLaidOut = false , inspectorExpanded = true;

	//each tab's list has its own name, so each keeps its own scroll
	private static final String[] TREE_NAMES = {"Outline Animations" , "Outline Tile Sets" , "Outline Visual" , "Outline Nonvisual" , "Outline Artboards" , "Outline Notes"};

	/**
	 * Denotes whether the user has expanded the specific part of the project heirarchy.
	 */
	private boolean
		//drop downs of the Nonvisual Layers tab
		expandNonvisual = false ,
		expandTagTypes = false ,
		expandEnumerations = false ,
		//sections of the inspector
		expandVisualLayers = true ,
		expandNonvisualLayers = false ,
		expandObjects = false ,
		expandTags = false ,
		expandOrigin = false ,
		expandFindValues = false ,
		expandControlPoints = false ,
		expandPalettes = true ,
		expandSubregions = true
		;

	//the subregion whose options are open in the palette inspector
	private Subregion selectedSubregion;

	//the layer type inspector's Find Values section
	private ConditionHighlight conditionHighlight;

	//animations whose frames are listed under them in the tree
	private final Set<Animation> expandedAnimations = Collections.newSetFromMap(new IdentityHashMap<>());

	private CSSSProject project;
	private Editor editor;
	private final SCNuklear nuklear;
	//the tree's window, and the inspector's below it
	private final SCETabbedUserInterface ui;
	private final SCUserInterface inspectorUI;
	//the tree's tabs, indexed by ANIMATIONS and the rest
	private final SCETab[] tabs = new SCETab[6];
	private final int[] windowSize = new int[2];

	//scroll the inspector is given next frame to show a shape or line picked on the canvas, or -1, and buffers to read its scroll into
	private int pendingInspectorScroll = -1;
	private final int[] scrollX = new int[1] , scrollY = new int[1];

	//reused for every label that isn't a constant or a name, so laying out allocates no strings
	private final StringBuilder label = new StringBuilder(128);

	//the small sections of the tree, refilled every frame through consumers made once
	private final ArrayList<Animation> animations = new ArrayList<>();
	private final ArrayList<VisualLayerPrototype> visualLayers = new ArrayList<>();
	private final ArrayList<NonVisualLayerPrototype> nonvisualLayers = new ArrayList<>();
	private final ArrayList<TagTypeDefinition> tagTypes = new ArrayList<>();
	private final ArrayList<NVQEnumeration> enumerations = new ArrayList<>();
	private final Consumer<Animation> addAnimation = animations::add;
	private final Consumer<VisualLayerPrototype> addVisualLayer = visualLayers::add;
	private final Consumer<NonVisualLayerPrototype> addNonvisualLayer = nonvisualLayers::add;
	private final Consumer<TagTypeDefinition> addTagTypeToList = tagTypes::add;
	private final Consumer<NVQEnumeration> addEnumeration = enumerations::add;

	//what the shown tab lists after the filter, refilled every frame by refreshShown. The lists above hold everything, for the selection
	private final ArrayList<Animation> shownAnimations = new ArrayList<>();
	private final ArrayList<TileSet> shownTileSets = new ArrayList<>();
	private final ArrayList<VisualLayerPrototype> shownVisualLayers = new ArrayList<>();
	private final ArrayList<NonVisualLayerPrototype> shownLayerTypes = new ArrayList<>();
	private final ArrayList<TagTypeDefinition> shownTagTypes = new ArrayList<>();
	private final ArrayList<NVQEnumeration> shownEnumerations = new ArrayList<>();
	private final ArrayList<TextNote> shownNotes = new ArrayList<>();
	//what the buttons to add do, made once
	private final Runnable newAnimation , newTileSet , newArtboard , newTextNote , newLayerType , newTagType , newEnumeration;

	//the tag type and payload of the next tag added in the artboard inspector
	private TagTypeDefinition addTagType;
	private int addTagPayload;
	//the origin being edited in the artboard inspector, in texels, and the frame data it was read from
	private FrameData originEdited;
	private float originX , originY;

	//the range being edited in the inspector of a scalar layer type, kept while that layer type stays selected
	private NonVisualLayerPrototype rangeEdited;
	private boolean rangeLimited;
	private double rangeMin , rangeMax;
	private String rangeProblem;

	//artboards matching the filter, in project order, and what they were last matched against
	private final ArrayList<Artboard> matchingArtboards = new ArrayList<>();
	private CSSSProject matchedProject = null;
	private int matchedVersion = -1 , numberArtboards = 0;
	private String filter = "";
	private boolean filterChanged = false;
	private final byte[] previousFilter = new byte[MAX_FILTER_LENGTH + 1];
	private int previousFilterLength = 0;
	private final Consumer<Artboard> matchArtboard = artboard -> {

		numberArtboards++;
		if(filter.isEmpty() || artboard.name.toLowerCase(Locale.ROOT).contains(filter)) matchingArtboards.add(artboard);

	};

	private final NkListView treeView = NkListView.calloc();

	private final ByteBuffer filterBuffer = memCalloc(MAX_FILTER_LENGTH + 1);
	private final IntBuffer filterLength = memCallocInt(1);
	//whether the filter field has the keyboard, so typing in it doesn't also trigger hotkeys
	private volatile boolean typingInFilter = false;

	/*
	 * What the inspector shows. An artboard selection is the project's current artboard rather than this, so clicking artboards on the
	 * canvas selects them here too.
	 */
	private boolean inspectingArtboard = true;
	private Object selected = null;

	//the current artboard last frame, to notice when it changes from elsewhere and scroll the tree to it
	private Artboard previousCurrentArtboard = null;
	//set when this panel changed the current artboard, which needs no scrolling
	private boolean selectedFromTree = false;

	//the last click on an artboard row, to notice double clicks; SCNuklear doesn't send Nuklear double click input
	private Artboard lastClickedArtboard = null;
	private long lastClickMillis = 0;

	private final ThumbnailCache thumbnails = new ThumbnailCache(THUMBNAIL_SIZE , 48 , 6);
	private final FramePreviewTarget inspectorThumbnail = new FramePreviewTarget();
	private final Matrix4f inspectorProjection = new Matrix4f();
	//artboard the inspector thumbnail should show, set by the layout for the renderer
	private volatile Artboard inspectorArtboard = null;

	/**
	 * Creates a right hand side panel.
	 *
	 * @param editor the editor
	 * @param nuklear Nuklear factory
	 */
	public RHSPanel(Editor editor , SCNuklear nuklear) {

		this.nuklear = nuklear;
		ui = new SCETabbedUserInterface(nuklear , 0.80f , -1f , 0.199f , 0.40f);
		ui.positioner.topY(TOP);
		ui.multiRow(true);
		ui.flags = UI_TITLED|UI_ICONIFYABLE|UI_UNSCROLLABLE;
		tabs[ANIMATIONS] = ui.addTab("Animations");
		tabs[TILE_SETS] = ui.addTab("Tile Sets");
		tabs[VISUAL_LAYERS] = ui.addTab("Visual Layers");
		tabs[NONVISUAL_LAYERS] = ui.addTab("Nonvisual Layers");
		tabs[ARTBOARDS] = ui.addTab("Artboards");
		tabs[TEXT_NOTES] = ui.addTab("Text Notes");
		ui.selectTab(tabs[ARTBOARDS]);

		this.editor = editor;
		newAnimation = editor::startNewAnimation;
		newTileSet = editor::startNewTileSet;
		newArtboard = editor::startNewArtboard;
		newTextNote = editor::startTextMenu;
		newLayerType = editor::startNewLayerType;
		newTagType = editor::startNewTagType;
		newEnumeration = () -> editor.startEnumerationMenu(null);
		conditionHighlight = new ConditionHighlight(editor);

		inspectorUI = new SCUserInterface(nuklear , "Inspector" , 0.80f , -1f , 0.199f , 0.50f);
		inspectorUI.flags = UI_TITLED|UI_BORDERED|UI_ICONIFYABLE|UI_UNSCROLLABLE;
		//under the tree's window, or under its title bar while it is minimized
		inspectorUI.positioner.topYSetter(this::inspectorTopY);
		inspectorUI.attachedLayout(context -> {

			try(MemoryStack stack = MemoryStack.stackPush()) {

				inspectorLaidOut = true;
				project = editor.project();
				placeWindows();
				if(project != null) layoutInspectorWindow(nuklear , context , stack);

			}

		});

		ui.attachedLayout((context) -> {

			try(MemoryStack stack = MemoryStack.stackPush()) {

				treeLaidOut = true;
				project = editor.project();
				placeWindows();
				if(project == null) {

					inspectorArtboard = null;
					typingInFilter = false;
					nk_layout_row_dynamic(context , 20 , 1);
					nk_text_wrap_colored(context , "No project is active." , yellow(stack));

					nk_layout_row_dynamic(context , 90 , 1);
					nk_text_wrap(context , "Create one with the \"Project\" button on the File Panel.");
					return;

				}

				layoutPanel(nuklear , context , stack);

			}

		});

	}

	/**
	 * Removes the tree's window while the palette editor is open, and the inspector's while there is no project, adding them back after.
	 * Called once per frame outside of laying out, since STEEL lays its user interfaces out by index and removing one mid layout would skip
	 * the next.
	 */
	public void updateWindows() {

		CSSSProject project = editor.project();
		boolean editing = project != null && project.paletteEditing();
		//whether the inspector was in Nuklear for the frame just laid out, so its flag says something
		boolean inspectorWasPresent = nuklear.hasUserInterface(inspectorUI);
		Popups.sync(nuklear , ui , !editing);
		Popups.sync(nuklear , inspectorUI , project != null);
		if(editing) typingInFilter = false;

		//the tree isn't laid out while the palette editor hides it, which isn't the same as minimized
		if(!editing) treeExpanded = treeLaidOut;
		treeLaidOut = false;
		if(inspectorWasPresent) inspectorExpanded = inspectorLaidOut;
		inspectorLaidOut = false;

	}

	//the inspector's top: flush under the tree's window, or a gap under its header while it is minimized. The header holds every row of tabs
	private int inspectorTopY() {

		if(treeExpanded) return ui.positioner.topY() + ui.positioner.height();
		return ui.positioner.topY() + (int) Math.ceil(ui.headerHeight()) + Popups.GAP;

	}

	/**
	 * Places the tree's window at the top of the column and the inspector's below it, or the inspector over the whole column while the
	 * palette editor is open. Called by both windows, since either may be the only one laid out; positions apply from the next frame.
	 */
	private void placeWindows() {

		boolean editing = project != null && project.paletteEditing();

		editor.windowDimensions(windowSize);
		int column = (int) (windowSize[1] * COLUMN_SHARE);
		int left = ui.positioner.leftX() , width = ui.positioner.width();
		if(editing) inspectorUI.positioner
			.leftX(left)
//			.topY(TOP)
			.width(width)
			.height(column);
		else {

			int treeHeight = (int) (column * TREE_SHARE);
			ui.positioner.height(treeHeight);
			inspectorUI.positioner
				.leftX(left)
//				.topY(TOP + treeHeight + Popups.GAP)
				.width(width)
				.height(column - treeHeight - Popups.GAP);

		}

	}

	/**
	 * Lays out the filter field and the tree, sizing the tree to fill its window.
	 */
	private void layoutPanel(SCNuklear nuklear , NkContext context , MemoryStack stack) {

		Artboard current = project.currentArtboard();
		boolean reveal = current != null && current != previousCurrentArtboard && !selectedFromTree;
		//selecting an artboard anywhere shows it in the inspector
		if(current != null && current != previousCurrentArtboard) inspectingArtboard = true;
		previousCurrentArtboard = current;
		selectedFromTree = false;

		if(reveal) ui.selectTab(tabs[ARTBOARDS]);
		int tab = shownTab();

		//Visual Layers has nothing to add, and the Nonvisual Layers drop downs have buttons of their own
		boolean hasAdd = tab == ANIMATIONS || tab == TILE_SETS || tab == ARTBOARDS || tab == TEXT_NOTES;

		NkRect region = nk_window_get_content_region(context , NkRect.malloc(stack));
		float spacing = context.style().window().spacing().y();
		int treeHeight = (int) Math.max(60 , region.h() - FILTER_ROW_HEIGHT - (hasAdd ? ADD_ROW_HEIGHT + spacing : 0) - 2 * spacing - 4);

		refreshSections();
		layoutFilter(context , tab);
		if(hasAdd) layoutAddRow(context , tab);

		if(reveal) scrollTreeTo(context , current , treeHeight);

		nk_layout_row_dynamic(context , treeHeight , 1);
		thumbnails.beginRequest();
		if(nk_list_view_begin(context , treeView , TREE_NAMES[tab] , NK_WINDOW_BORDER , ROW_HEIGHT , numberRows(tab))) {

			int end = treeView.begin() + treeView.count();
			for(int i = treeView.begin() ; i < end ; i++) layoutRow(context , stack , tab , i);
			nk_list_view_end(treeView);

		}

		thumbnails.endRequest();

	}

	/**
	 * Returns the index of the tab of the tree that is selected, such as {@link #ARTBOARDS}.
	 */
	private int shownTab() {

		SCETab selected = ui.selectedTab();
		for(int i = 0 ; i < tabs.length ; i++) if(tabs[i] == selected) return i;
		return ARTBOARDS;

	}

	/**
	 * Lays out the row at the top of a tab with a count of what it lists and a button to add one.
	 */
	private void layoutAddRow(NkContext context , int tab) {

		nk_layout_row_template_begin(context , ADD_ROW_HEIGHT);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_push_static(context , ADD_BUTTON_WIDTH);
		nk_layout_row_template_end(context);

		nk_text(context , countLabel(tab) , OPTION_TEXT);

		if(nk_button_text(context , "Add")) switch(tab) {
			case ANIMATIONS -> newAnimation.run();
			case TILE_SETS -> newTileSet.run();
			case ARTBOARDS -> newArtboard.run();
			default -> newTextNote.run();
		}

	}

	/**
	 * Builds in the shared label the name of a tab's items with how many there are, and how many of them the filter leaves.
	 */
	private StringBuilder countLabel(int tab) {

		String name = switch(tab) {
			case ANIMATIONS -> "Animations";
			case TILE_SETS -> "Tile Sets";
			case TEXT_NOTES -> "Text Notes";
			default -> "Artboards";
		};

		return count(name , shownCount(tab) , totalCount(tab));

	}

	/**
	 * Returns how many items the shown tab lists after the filter.
	 */
	private int shownCount(int tab) {

		return switch(tab) {
			case ANIMATIONS -> shownAnimations.size();
			case TILE_SETS -> shownTileSets.size();
			case VISUAL_LAYERS -> shownVisualLayers.size();
			case NONVISUAL_LAYERS -> shownLayerTypes.size() + shownTagTypes.size() + shownEnumerations.size();
			case TEXT_NOTES -> shownNotes.size();
			default -> matchingArtboards.size();
		};

	}

	/**
	 * Returns how many items the tab has, with no filter.
	 */
	private int totalCount(int tab) {

		return switch(tab) {
			case ANIMATIONS -> animations.size();
			case TILE_SETS -> project.getTileSets().size();
			case VISUAL_LAYERS -> visualLayers.size();
			case NONVISUAL_LAYERS -> nonvisualLayers.size() + tagTypes.size() + enumerations.size();
			case TEXT_NOTES -> project.textNotes().size();
			default -> numberArtboards;
		};

	}

	/**
	 * Fills the lists of what the shown tab lists with the items matching the filter.
	 */
	private void refreshShown(int tab) {

		switch(tab) {
			case ANIMATIONS -> collect(animations , shownAnimations);
			case TILE_SETS -> collect(project.getTileSets() , shownTileSets);
			case VISUAL_LAYERS -> collect(visualLayers , shownVisualLayers);
			case NONVISUAL_LAYERS -> {

				collect(nonvisualLayers , shownLayerTypes);
				collect(tagTypes , shownTagTypes);
				collect(enumerations , shownEnumerations);

			}
			case TEXT_NOTES -> collect(project.textNotes() , shownNotes);
			default -> {}
		}

	}

	//copies the items of source matching the filter into shown, allocating nothing but when shown grows
	private <T> void collect(List<T> source , ArrayList<T> shown) {

		shown.clear();
		for(int i = 0 ; i < source.size() ; i++) {

			T item = source.get(i);
			if(filter.isEmpty() || matchesFilter(item)) shown.add(item);

		}

	}

	//whether the name of the item contains the filter, ignoring case
	private boolean matchesFilter(Object item) {

		CharSequence name = switch(item) {
			case Animation animation -> animation.name();
			case TileSet tileSet -> tileSet.name();
			case VisualLayerPrototype layer -> layer.name();
			case NonVisualLayerPrototype layer -> layer.name();
			case TagTypeDefinition type -> type.name();
			case NVQEnumeration enumeration -> enumeration.name();
			case TextNote note -> appendTextNoteName(label() , note);
			default -> "";
		};

		int length = filter.length();
		for(int start = 0 ; start + length <= name.length() ; start++) {

			int i = 0;
			while(i < length && Character.toLowerCase(name.charAt(start + i)) == filter.charAt(i)) i++;
			if(i == length) return true;

		}

		return false;

	}

	private StringBuilder count(String name , int shown , int total) {

		StringBuilder count = label().append(name).append(" (");
		if(shown != total) count.append(shown).append('/');
		return count.append(total).append(')');

	}

	/**
	 * Lays out the inspector, filling its window: the palettes and subregions while the palette editor is open, otherwise whatever is
	 * selected.
	 */
	private void layoutInspectorWindow(SCNuklear nuklear , NkContext context , MemoryStack stack) {

		NkRect region = nk_window_get_content_region(context , NkRect.malloc(stack));
		nk_layout_row_dynamic(context , Math.max(60 , region.h() - 4) , 1);
		if(pendingInspectorScroll >= 0) {

			nk_group_set_scroll(context , "Inspector" , 0 , pendingInspectorScroll);
			pendingInspectorScroll = -1;

		}

		boolean editing = project.paletteEditing();
		CharSequence title = editing ? "Palette" : inspectorTitle(label());
		if(nk_group_begin_titled(context , "Inspector" , title , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			if(editing) {

				inspectorArtboard = null;
				paletteInspector(context , stack , project.paletteSet());

			} else {

				palettesChooser(context , stack , project.paletteSet());
				layoutInspector(nuklear , context , stack);

			}

			nk_group_end(context);

		} else inspectorArtboard = null;

	}

	/*
	 * Palettes
	 */

	/**
	 * Lays out the palettes of the project, so a variant can be shown while drawing. Only laid out if the project has more than one.
	 */
	private void palettesChooser(NkContext context , MemoryStack stack , PaletteSet set) {

		List<PaletteSet.Entry> entries = set.entries();
		if(entries.size() < 2) return;

		expandPalettes = dropDown(context , 0 , label().append("Shown Palette: ").append(set.shown().name()) , expandPalettes);
		if(!expandPalettes) return;
		paletteRows(context , stack , set);

	}

	private void paletteRows(NkContext context , MemoryStack stack , PaletteSet set) {

		List<PaletteSet.Entry> entries = set.entries();
		int shown = set.shownIndex();
		for(int i = 0 ; i < entries.size() ; i++) {

			indentedRow(context , 22 , 1 , 1);
			if(nk_selectable_text(context , entries.get(i).name() , OPTION_TEXT , toByte(stack , i == shown)) && i != shown) set.show(i);

		}

	}

	/**
	 * Lays out the palette inspector: the palettes, which one is shown and edited, and the subregions with their options.
	 */
	private void paletteInspector(NkContext context , MemoryStack stack , PaletteSet set) {

		expandPalettes = dropDown(context , 0 , label().append("Palettes (").append(set.entries().size()).append(')') , expandPalettes);
		if(expandPalettes) {

			paletteRows(context , stack , set);

			PaletteSet.Entry shown = set.shown();
			indentedRow(context , 30 , 1 , 3);
			if(nk_button_text(context , "Duplicate")) editor.eventPush(new AddPaletteEvent(set , uniquePaletteName(set , shown.name() + " Copy")));
			if(nk_button_text(context , "Rename")) editor.startDetailedInputBox(
				"Rename Palette" ,
				"Enter a new name for " + shown.name() + "." ,
				SCNuklear.NO_FILTER ,
				48 ,
				name -> {

					if(!name.isBlank()) editor.eventPush(new RenamePaletteEvent(set , shown , name.strip()));

				} ,
				() -> {}
			);

			if(shown != set.primary() && nk_button_text(context , "Delete")) editor.eventPush(new RemovePaletteEvent(set , shown));

		}

		//art copied from artboards into the palette can be pointed at its new cells, which only the primary palette's cells allow
		indentedRow(context , 30 , 0 , 1);
		if(set.shown() == set.primary()) {

			boolean remap = editor.remapImports();
			if(nk_checkbox_text(context , "Point copied pixels at their new cells" , toByte(stack , remap))) editor.remapImports(!remap);

		} else nk_text(context , "Show the primary palette to remap copies" , OPTION_TEXT);

		List<Subregion> subregions = set.subregions();
		if(selectedSubregion != null && !subregions.contains(selectedSubregion)) selectedSubregion = null;

		Subregion solo = set.solo();
		if(solo != null) {

			indentedRow(context , 30 , 0 , 2);
			nk_text(context , label().append("Soloing ").append(solo.name()) , OPTION_TEXT);
			if(nk_button_text(context , "Stop Solo")) set.solo(null);

		}

		expandSubregions = dropDown(context , 0 , label().append("Subregions (").append(subregions.size()).append(')') , expandSubregions);
		if(!expandSubregions) return;

		if(subregions.isEmpty()) {

			indentedRow(context , 40 , 1 , 1);
			nk_text_wrap(context , "Drag over the palette with the Subregion brush to mark one.");
			return;

		}

		for(Subregion region : subregions) {

			nk_layout_row_template_begin(context , OBJECT_ROW_HEIGHT);
			nk_layout_row_template_push_static(context , INDENT);
			nk_layout_row_template_push_dynamic(context);
			nk_layout_row_template_push_static(context , 46);
			nk_layout_row_template_end(context);
			nk_spacer(context);

			if(nk_widget_is_hovered(context)) editor.hoveredSubregion(region);
			label().append(region.name()).append(", ").append(region.width()).append(" x ").append(region.height())
				.append(" at (").append(region.leftX()).append(", ").append(region.bottomY()).append(')');
			if(nk_selectable_text(context , label , OPTION_TEXT , toByte(stack , selectedSubregion == region))) {

				selectedSubregion = selectedSubregion == region ? null : region;

			}

			if(nk_button_text(context , solo == region ? "Solo'd" : "Solo")) set.solo(solo == region ? null : region);
			if(selectedSubregion == region) subregionOptions(context , set , region);

		}

	}

	/**
	 * Lays out the options of a subregion: its rectangle, Rename and Delete. The palette's colors never move with it.
	 */
	private void subregionOptions(NkContext context , PaletteSet set , Subregion region) {

		int left = region.leftX() , bottom = region.bottomY() , width = region.width() , height = region.height();
		int max = ArtboardPalette.MAX_WIDTH;

		indentedRow(context , 30 , 2 , 2);
		int newLeft = nk_propertyi(context , "X" , 0 , left , max - 1 , 1 , 1f);
		int newBottom = nk_propertyi(context , "Y" , 0 , bottom , max - 1 , 1 , 1f);
		indentedRow(context , 30 , 2 , 2);
		int newWidth = nk_propertyi(context , "Width" , 1 , width , max , 1 , 1f);
		int newHeight = nk_propertyi(context , "Height" , 1 , height , max , 1 , 1f);

		if(newLeft != left || newBottom != bottom || newWidth != width || newHeight != height) {

			editor.eventPush(new EditSubregionEvent(set , region , region.name() , newLeft , newBottom , newWidth , newHeight));

		}

		indentedRow(context , 30 , 2 , 2);
		if(nk_button_text(context , "Rename")) editor.startDetailedInputBox(
			"Rename Subregion" ,
			"Enter a new name for " + region.name() + "." ,
			SCNuklear.NO_FILTER ,
			48 ,
			name -> {

				if(!name.isBlank()) editor.eventPush(new EditSubregionEvent(
					set ,
					region ,
					name.strip() ,
					region.leftX() ,
					region.bottomY() ,
					region.width() ,
					region.height()
				));

			} ,
			() -> {}
		);

		if(nk_button_text(context , "Delete")) editor.eventPush(new RemoveSubregionEvent(set , region));

		//copies art selected on an artboard into the subregion, from its top left corner
		if(editor.canImportSelection()) {

			indentedRow(context , 30 , 2 , 1);
			if(nk_button_text(context , "Copy Selection Here")) editor.importSelectionInto(region);

		} else {

			indentedRow(context , 40 , 2 , 1);
			nk_text_wrap(context , "Select an area of an artboard with Select Area to copy it here.");

		}

	}

	//the given name, or it followed by the lowest number no palette is named
	private static String uniquePaletteName(PaletteSet set , String name) {

		String candidate = name;
		for(int n = 2 ; ; n++) {

			boolean taken = false;
			for(PaletteSet.Entry x : set.entries()) if(x.name().equals(candidate)) taken = true;
			if(!taken) return candidate;
			candidate = name + " " + n;

		}

	}

	/*
	 * Tree
	 */

	/**
	 * Refills the small sections of the tree, and rebuilds the list of artboards matching the filter if the project, its artboards or the
	 * filter changed.
	 */
	private void refreshSections() {

		animations.clear();
		project.forEachAnimation(addAnimation);
		visualLayers.clear();
		project.forEachVisualLayerPrototype(addVisualLayer);
		nonvisualLayers.clear();
		project.forEachNonVisualLayerPrototype(addNonvisualLayer);
		tagTypes.clear();
		project.nonVisualSchema().tagTypes().forEach(addTagTypeToList);
		enumerations.clear();
		project.nonVisualSchema().enumerations().forEach(addEnumeration);
		refreshMatchingArtboards();

	}

	/**
	 * Rebuilds the list of artboards matching the filter if the project, its artboards or the filter changed since it was last built.
	 */
	private void refreshMatchingArtboards() {

		readFilter();
		int version = project.artboardListVersion();
		if(project == matchedProject && version == matchedVersion && !filterChanged) return;

		matchingArtboards.clear();
		numberArtboards = 0;
		project.forEachArtboard(matchArtboard);

		matchedProject = project;
		matchedVersion = version;
		filterChanged = false;

	}

	/**
	 * Updates {@link #filter} if the text in the filter field changed, comparing its bytes so that nothing is allocated when it didn't.
	 */
	private void readFilter() {

		int length = filterLength.get(0);
		boolean same = length == previousFilterLength;
		for(int i = 0 ; same && i < length ; i++) same = filterBuffer.get(i) == previousFilter[i];
		if(same) return;

		for(int i = 0 ; i < length ; i++) previousFilter[i] = filterBuffer.get(i);
		previousFilterLength = length;
		filter = length == 0 ? "" : memUTF8(filterBuffer , length).trim().toLowerCase(Locale.ROOT);
		filterChanged = true;

	}

	/**
	 * Lays out the field that filters what the shown tab lists by name, and how many items match it.
	 */
	private void layoutFilter(NkContext context , int tab) {

		nk_layout_row_template_begin(context , FILTER_ROW_HEIGHT);
		nk_layout_row_template_push_static(context , 40);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_push_static(context , 80);
		nk_layout_row_template_end(context);

		nk_text(context , "Filter" , OPTION_TEXT);
		int state = nk_edit_string(context , NK_EDIT_FIELD , filterBuffer , filterLength , MAX_FILTER_LENGTH + 1 , SCNuklear.NO_FILTER);
		typingInFilter = (state & NK_EDIT_ACTIVE) != 0;
		//so what was just typed filters the list this frame
		refreshMatchingArtboards();
		refreshShown(tab);

		StringBuilder count = label();
		if(!filter.isEmpty()) count.append(shownCount(tab)).append('/');
		nk_text(context , count.append(totalCount(tab)) , TEXT_RIGHT|TEXT_CENTERED);

	}

	/**
	 * Returns the number of rows of the animations tab: one per listed animation, plus the frames of expanded animations.
	 */
	private int animationRows() {

		int rows = 0;
		for(int i = 0 ; i < shownAnimations.size() ; i++) {

			Animation animation = shownAnimations.get(i);
			rows += 1 + (expandedAnimations.contains(animation) ? animation.numberFrames() : 0);

		}

		return rows;

	}

	/**
	 * Returns the number of rows of the given tab.
	 */
	private int numberRows(int tab) {

		return switch(tab) {
			case ANIMATIONS -> animationRows();
			case TILE_SETS -> shownTileSets.size();
			case VISUAL_LAYERS -> shownVisualLayers.size();
			//the three headers, and the items of the drop downs that are open
			case NONVISUAL_LAYERS -> 3 +
				(expandNonvisual ? shownLayerTypes.size() : 0) +
				(expandTagTypes ? shownTagTypes.size() : 0) +
				(expandEnumerations ? shownEnumerations.size() : 0);
			case TEXT_NOTES -> shownNotes.size();
			default -> matchingArtboards.size();
		};

	}

	/**
	 * Scrolls the artboards tab so the row of {@code artboard} is in the middle, if it is listed.
	 */
	private void scrollTreeTo(NkContext context , Artboard artboard , int treeHeight) {

		int index = matchingArtboards.indexOf(artboard);
		if(index == -1) return;

		//the list view spaces rows by their height plus the window's item spacing
		float pitch = ROW_HEIGHT + context.style().window().spacing().y();
		nk_group_set_scroll(context , TREE_NAMES[ARTBOARDS] , 0 , (int) Math.max(0 , index * pitch - treeHeight / 2f));

	}

	/**
	 * Lays out the row of the given tab at {@code index}.
	 */
	private void layoutRow(NkContext context , MemoryStack stack , int tab , int index) {

		switch(tab) {

			case ANIMATIONS -> layoutAnimationsRow(context , stack , index);
			case TILE_SETS -> layoutTileSetRow(context , shownTileSets.get(index));
			case VISUAL_LAYERS -> {

				VisualLayerPrototype layer = shownVisualLayers.get(index);
				rowTemplate(context , 0 , false , 0);
				if(nk_selectable_text(context , layer.name() , OPTION_TEXT , asByte(isSelected(layer)))) select(layer);

			}

			case NONVISUAL_LAYERS -> layoutNonvisualRow(context , index);
			case TEXT_NOTES -> {

				TextNote note = shownNotes.get(index);
				rowTemplate(context , 0 , false , 0);
				if(nk_selectable_text(context , appendTextNoteName(label() , note) , OPTION_TEXT , asByte(isSelected(note)))) select(note);

			}

			default -> layoutArtboardRow(context , stack , matchingArtboards.get(index) , 0);

		}

	}

	/**
	 * Lays out the row of the animations tab at {@code index}: the animations, with the frames of the expanded ones under them.
	 */
	private void layoutAnimationsRow(NkContext context , MemoryStack stack , int index) {

		int row = index;
		for(int i = 0 ; i < shownAnimations.size() ; i++) {

			Animation animation = shownAnimations.get(i);
			if(row-- == 0) {

				layoutAnimationRow(context , animation);
				return;

			}

			if(!expandedAnimations.contains(animation)) continue;
			if(row < animation.numberFrames()) {

				layoutArtboardRow(context , stack , animation.getFrame(row).board() , 1);
				return;

			}

			row -= animation.numberFrames();

		}

	}

	/**
	 * Lays out the row of the Nonvisual Layers tab at {@code index}: the drop downs of layer types, tag types and enumerations, each with a
	 * button to add, and the items of the open ones under them.
	 */
	private void layoutNonvisualRow(NkContext context , int index) {

		int row = index;

		if(row-- == 0) {

			expandNonvisual = section(context , count("Layer Types" , shownLayerTypes.size() , nonvisualLayers.size()) , expandNonvisual , newLayerType);
			return;

		}

		if(expandNonvisual) {

			if(row < shownLayerTypes.size()) {

				NonVisualLayerPrototype layer = shownLayerTypes.get(row);
				rowTemplate(context , 1 , false , 0);
				label().append(layer.UIString());
				if(nk_selectable_text(context , label , OPTION_TEXT , asByte(isSelected(layer)))) select(layer);
				return;

			}

			row -= shownLayerTypes.size();

		}

		if(row-- == 0) {

			expandTagTypes = section(context , count("Tag Types" , shownTagTypes.size() , tagTypes.size()) , expandTagTypes , newTagType);
			return;

		}

		if(expandTagTypes) {

			if(row < shownTagTypes.size()) {

				TagTypeDefinition type = shownTagTypes.get(row);
				rowTemplate(context , 1 , false , 0);
				if(nk_selectable_text(context , type.name() , OPTION_TEXT , asByte(isSelected(type)))) select(type);
				return;

			}

			row -= shownTagTypes.size();

		}

		if(row-- == 0) {

			expandEnumerations = section(context , count("Enumerations" , shownEnumerations.size() , enumerations.size()) , expandEnumerations , newEnumeration);
			return;

		}

		if(expandEnumerations && row < shownEnumerations.size()) {

			NVQEnumeration enumeration = shownEnumerations.get(row);
			rowTemplate(context , 1 , false , 0);
			if(nk_selectable_text(context , enumeration.name() , OPTION_TEXT , asByte(isSelected(enumeration)))) select(enumeration);

		}

	}

	/**
	 * Lays out an animation's row, which selects it and expands or collapses its frames when clicked.
	 */
	private void layoutAnimationRow(NkContext context , Animation animation) {

		boolean expanded = expandedAnimations.contains(animation);

		rowTemplate(context , 0 , false , 80);
		if(nk_selectable_symbol_text(context , toMenuSymbol(expanded) , animation.name() , OPTION_TEXT , asByte(isSelected(animation)))) {

			if(expanded) expandedAnimations.remove(animation);
			else expandedAnimations.add(animation);
			select(animation);
			project.currentAnimation(animation);

		}

		nk_text(context , label().append(animation.numberFrames()).append(" frames") , TEXT_RIGHT|TEXT_CENTERED);

	}
	
	/**
	 * Lays out a tile set's row: its name, and how many tiles it has on the right. Selecting one makes it the current tile set.
	 */
	private void layoutTileSetRow(NkContext context , TileSet tileset) {

		rowTemplate(context , 0 , false , 80);
		if(nk_selectable_text(context , tileset.name() , OPTION_TEXT , asByte(isSelected(tileset)))) {

			select(tileset);
			project.currentTileSet(tileset);

		}

		nk_text(context , label().append(tileset.numberTiles()).append(" tiles") , TEXT_RIGHT|TEXT_CENTERED);

	}

	/**
	 * Lays out the row of a section of the tree, with a button to add to the section if {@code onAdd} isn't <code>null</code>. Returns
	 * whether the section is expanded afterward.
	 */
	private boolean section(NkContext context , CharSequence title , boolean expanded , Runnable onAdd) {

		rowTemplate(context , 1 , false , onAdd != null ? ROW_HEIGHT : 0);
		if(nk_selectable_symbol_text(context , toMenuSymbol(expanded) , title , OPTION_TEXT , asByte(expanded))) expanded = !expanded;
		if(onAdd != null && nk_button_text(context , "+")) onAdd.run();
		return expanded;

	}

	/**
	 * Lays out an artboard's row: its thumbnail, name and size. Clicking selects the artboard, and double clicking also moves the camera to
	 * it.
	 */
	private void layoutArtboardRow(NkContext context , MemoryStack stack , Artboard artboard , int depth) {

		boolean current = project.currentArtboard() == artboard && inspectingArtboard;

		rowTemplate(context , depth , true , 50);

		thumbnails.want(artboard);
		boolean clicked = nk_widget_is_mouse_clicked(context , NK_BUTTON_LEFT);
		int texture = thumbnails.texture(artboard);
		if(texture != 0) nk_image(context , nk_image_id(texture , NkImage.malloc(stack)));
		else nk_spacer(context);

		CharSequence name = project.isCopy(artboard) ? label().append(artboard.name).append(" (alias)") : artboard.name;
		clicked |= nk_selectable_text(context , name , OPTION_TEXT , toByte(stack , current));
		nk_text(context , label().append(artboard.width()).append('x').append(artboard.height()) , TEXT_RIGHT|TEXT_CENTERED);

		if(!clicked) return;

		long now = System.currentTimeMillis();
		if(artboard == lastClickedArtboard && now - lastClickMillis <= UIUtils.DOUBLE_CLICK_MILLIS) editor.moveCameraToFit(artboard);
		lastClickedArtboard = artboard;
		lastClickMillis = now;

		selectedFromTree = true;
		inspectingArtboard = true;
		project.currentArtboard(artboard);

	}

	/**
	 * Begins a row of the tree: an indent for {@code depth}, a thumbnail column if {@code thumbnail}, a column taking the remaining width,
	 * and a trailing column {@code trailing} pixels wide if it isn't 0.
	 */
	private void rowTemplate(NkContext context , int depth , boolean thumbnail , int trailing) {

		nk_layout_row_template_begin(context , ROW_HEIGHT);
		if(depth > 0) nk_layout_row_template_push_static(context , depth * INDENT);
		if(thumbnail) nk_layout_row_template_push_static(context , THUMBNAIL_SIZE);
		nk_layout_row_template_push_dynamic(context);
		if(trailing > 0) nk_layout_row_template_push_static(context , trailing);
		nk_layout_row_template_end(context);
		if(depth > 0) nk_spacer(context);

	}

	private void select(Object object) {

		selected = object;
		inspectingArtboard = false;

	}

	private boolean isSelected(Object object) {

		return !inspectingArtboard && selected == object;

	}

	/*
	 * Inspector
	 */

	/**
	 * Appends the title of the inspector, what it is showing, to {@code title} and returns it.
	 */
	private CharSequence inspectorTitle(StringBuilder title) {

		if(inspectingArtboard) {

			Artboard artboard = project.currentArtboard();
			return artboard == null ? "Inspector" : artboard.name;

		}

		if(selected instanceof Animation animation) return title.append("Animation ").append(animation.name());
		if(selected instanceof TileSet tileSet) return title.append("Tile Set ").append(tileSet.name());
		if(selected instanceof VisualLayerPrototype layer) return title.append("Visual Layer ").append(layer.name());
		if(selected instanceof NonVisualLayerPrototype layer) return title.append("Layer Type ").append(layer.name());
		if(selected instanceof TagTypeDefinition type) return title.append("Tag Type ").append(type.name());
		if(selected instanceof NVQEnumeration enumeration) return title.append("Enumeration ").append(enumeration.name());
		if(selected instanceof TextNote note) return appendTextNoteName(title.append("Text Note ") , note);
		return "Inspector";

	}

	/**
	 * Lays out the details and operations of whatever is selected.
	 */
	private void layoutInspector(SCNuklear nuklear , NkContext context , MemoryStack stack) {

		dropDeletedSelection();

		Artboard artboard = inspectingArtboard ? project.currentArtboard() : null;
		inspectorArtboard = artboard;

		if(artboard != null) artboardInspector(nuklear , context , stack , artboard);
		else if(selected instanceof Animation animation) animationInspector(context , stack , animation);
		else if(selected instanceof TileSet tileSet) tileSetInspector(context , tileSet);
		else if(selected instanceof VisualLayerPrototype layer) visualLayerInspector(nuklear , context , layer);
		else if(selected instanceof NonVisualLayerPrototype layer) nonvisualLayerInspector(nuklear , context , stack , layer);
		else if(selected instanceof TagTypeDefinition type) tagTypeInspector(nuklear , context , type);
		else if(selected instanceof NVQEnumeration enumeration) enumerationInspector(context , stack , enumeration);
		else if(selected instanceof TextNote note) textNoteInspector(context , note);
		else {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "Select something in the tree above, or click an artboard on the canvas.");

		}

	}

	/**
	 * Forgets the selection if it was removed from the project.
	 */
	private void dropDeletedSelection() {

		if(inspectingArtboard || selected == null) return;

		//the section lists were refilled this frame, before the inspector is laid out
		boolean exists = false;
		if(selected instanceof Animation animation) exists = animations.contains(animation);
		else if(selected instanceof TileSet tileSet) exists = project.getTileSets().contains(tileSet);
		else if(selected instanceof TextNote note) exists = project.hasTextNote(note);
		else if(selected instanceof VisualLayerPrototype layer) exists = visualLayers.contains(layer);
		else if(selected instanceof NonVisualLayerPrototype layer) exists = nonvisualLayers.contains(layer);
		else if(selected instanceof TagTypeDefinition type) exists = tagTypes.contains(type);
		else if(selected instanceof NVQEnumeration enumeration) exists = enumerations.contains(enumeration);

		if(!exists) selected = null;

	}

	/**
	 * Lays out the thumbnail, details and operations of {@code artboard}, then its layers, shapes and lines.
	 */
	private void artboardInspector(SCNuklear nuklear , NkContext context , MemoryStack stack , Artboard artboard) {

		//a larger thumbnail beside the artboard's details
		nk_layout_row_template_begin(context , INSPECTOR_THUMBNAIL_SIZE);
		nk_layout_row_template_push_static(context , INSPECTOR_THUMBNAIL_SIZE);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_end(context);

		int texture = inspectorThumbnail.texture();
		if(texture != 0) nk_image(context , nk_image_id(texture , NkImage.malloc(stack)));
		else nk_spacer(context);

		if(nk_group_begin(context , "Artboard Details" , NK_WINDOW_NO_SCROLLBAR)) {

			nk_layout_row_dynamic(context , 18 , 1);
			nk_text(context , label().append(artboard.width()).append(" x ").append(artboard.height()) , OPTION_TEXT);
			nk_layout_row_dynamic(context , 18 , 1);
			nk_text(context , artboardStatus(label() , artboard) , OPTION_TEXT);
			nk_group_end(context);

		}

		nk_layout_row_dynamic(context , 30 , 3);
		if(nk_button_text(context , "Go To")) editor.moveCameraToFit(artboard);
		if(nk_button_text(context , "Copy")) editor.eventPush(new DeepCopyArtboardEvent(project , artboard));
		if(artboard.isShallowCopy()) {

			if(nk_button_text(context , "Go To Source")) editor.moveCameraToFit(project.getSource(artboard));

		} else if(nk_button_text(context , "Remove")) editor.eventPush(new RemoveArtboardEvent(project , artboard));

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Rename")) editor.startRenameArtboard();
		if(nk_button_text(context , "Break Apart")) editor.startBreakApart();

		//only loose artboards are in the rows the top row bounds
		if(project.isLoose(artboard)) {

			boolean appended = project.isAppendedToTopRow(artboard);
			nk_layout_row_dynamic(context , 20 , 1);
			if(nk_checkbox_text(context , "Append To Top Row" , toByte(stack , appended))) {

				project.setAppendedToTopRow(artboard , !appended);
				project.arrangeArtboards();

			}

		}

		//placed tiles show their tile as it is, so they can't be turned with the rest of the artboard
		if(artboard.hasPlacedTiles()) {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "This artboard has a level or placed tiles, so it can't be reflected or rotated.");

		} else {

			nk_layout_row_dynamic(context , 30 , 3);
			if(nk_button_text(context , "Reflect X")) {

				editor.eventPush(new TransformArtboardEvent(project , artboard , ArtboardTransform.REFLECT_X));

			}

			if(nk_button_text(context , "Reflect Y")) {

				editor.eventPush(new TransformArtboardEvent(project , artboard , ArtboardTransform.REFLECT_Y));

			}

			//a quarter turn of an artboard that is not square would cut pixels off, so those get a half turn instead
			if(nk_button_text(context , "Rotate")) editor.eventPush(new TransformArtboardEvent(
				project ,
				artboard ,
				artboard.width() == artboard.height() ? ArtboardTransform.ROTATE_90 : ArtboardTransform.ROTATE_180
			));

		}

		layersInspector(context , stack , artboard);
		tagsInspector(context , stack , artboard);
		originInspector(context , artboard);
		objectsInspector(nuklear , context , stack , artboard);

	}

	/**
	 * Lays out the tags of {@code artboard}, each with a button removing it, and a row adding one. Shallow copies share their source's
	 * tags, as NVQ exports them as one frame.
	 */
	private void tagsInspector(NkContext context , MemoryStack stack , Artboard artboard) {

		FrameData frame = artboard.frameData();
		List<FrameData.Tag> tags = frame.tags();
		expandTags = dropDown(context , 1 , label().append("Tags (").append(tags.size()).append(')') , expandTags);
		if(!expandTags) return;

		for(int i = 0 ; i < tags.size() ; i++) {

			FrameData.Tag tag = tags.get(i);
			trailingButtonRow(context , 2 , 25);
			nk_text(context , appendTag(label() , tag) , TEXT_LEFT|TEXT_CENTERED);
			if(nk_button_text(context , "X")) {

				editor.eventPush(new RemoveTagEvent(frame , i));
				break;

			}

		}

		if(tagTypes.isEmpty()) {

			indentedRow(context , 40 , 2 , 1);
			nk_text_wrap(context , "Make a tag type in the Tag Types section of the tree to add tags.");
			return;

		}

		if(addTagType == null || !tagTypes.contains(addTagType)) {

			addTagType = tagTypes.get(0);
			addTagPayload = 0;

		}

		float width = inspectorUI.positioner.width() - 30;
		indentedRow(context , 25 , 2 , 1);
		if(nk_combo_begin_text(context , label().append("Add: ").append(addTagType.name()) , NkVec2.malloc(stack).set(width , 160))) {

			for(TagTypeDefinition x : tagTypes) {

				nk_layout_row_dynamic(context , 25 , 1);
				if(nk_combo_item_text(context , x.name() , TEXT_LEFT|TEXT_CENTERED) && x != addTagType) {

					addTagType = x;
					addTagPayload = x.hasRange() ? x.min() : 0;

				}

			}

			nk_combo_end(context);

		}

		switch(addTagType.payloadKind()) {

			case NONE -> addTagPayload = 0;
			case INTEGER -> {

				int min = addTagType.hasRange() ? addTagType.min() : Integer.MIN_VALUE , max = addTagType.hasRange() ? addTagType.max() : Integer.MAX_VALUE;
				indentedRow(context , 25 , 2 , 1);
				addTagPayload = nk_propertyi(context , "#Payload:" , min , Math.clamp(addTagPayload , min , max) , max , 1 , 0.25f);

			}

			case NAMED -> {

				indentedRow(context , 25 , 2 , 1);
				String valueName = addTagType.enumeration().nameOf(addTagPayload);
				CharSequence shown = valueName != null ? label().append(valueName) : label().append(addTagPayload);
				if(nk_combo_begin_text(context , shown , NkVec2.malloc(stack).set(width , 160))) {

					for(NVQEnumeration.Entry x : addTagType.enumeration().entries()) {

						nk_layout_row_dynamic(context , 25 , 1);
						if(nk_combo_item_text(context , x.name() , TEXT_LEFT|TEXT_CENTERED)) addTagPayload = x.value();

					}

					nk_combo_end(context);

				}

				indentedRow(context , 25 , 2 , 1);
				addTagPayload = nk_propertyi(context , "#Value:" , Integer.MIN_VALUE , addTagPayload , Integer.MAX_VALUE , 1 , 0.25f);

			}

		}

		indentedRow(context , 30 , 2 , 1);
		if(nk_button_text(context , "Add Tag") && addTagType.accepts(addTagPayload)) {

			editor.eventPush(new AddTagEvent(frame , new FrameData.Tag(addTagType , addTagPayload)));

		}

	}

	/**
	 * Appends how a tag reads, such as {@code Spawn = muzzle}, without allocating.
	 */
	private static StringBuilder appendTag(StringBuilder text , FrameData.Tag tag) {

		TagTypeDefinition type = tag.type();
		text.append(type.name());
		switch(type.payloadKind()) {

			case NONE -> {}
			case INTEGER -> text.append(" = ").append(tag.payload());
			case NAMED -> {

				String valueName = type.enumeration().nameOf(tag.payload());
				text.append(" = ");
				if(valueName != null) text.append(valueName);
				else text.append(tag.payload());

			}

		}

		return text;

	}

	/**
	 * Lays out the origin of {@code artboard}, the point NVQ placements position it by: number fields applied with a button, buttons for
	 * common spots, and one choosing the brush that places it by clicking. The origin shows on the canvas while this is open.
	 */
	private void originInspector(NkContext context , Artboard artboard) {

		expandOrigin = dropDown(context , 1 , "Origin" , expandOrigin);
		if(!expandOrigin) return;
		editor.showOrigin();

		FrameData frame = artboard.frameData();
		float currentX = (float) (frame.originX() / 16777216.0) , currentY = (float) (frame.originY() / 16777216.0);
		if(originEdited != frame) {

			originEdited = frame;
			originX = currentX;
			originY = currentY;

		}

		indentedRow(context , 25 , 2 , 2);
		originX = nk_propertyf(context , "#X:" , -1048576f , originX , 2097152f , 0.5f , 0.1f);
		originY = nk_propertyf(context , "#Y:" , -1048576f , originY , 2097152f , 0.5f , 0.1f);
		if(originX != currentX || originY != currentY) {

			indentedRow(context , 30 , 2 , 2);
			if(nk_button_text(context , "Apply")) setOrigin(frame , originX , originY);
			if(nk_button_text(context , "Revert")) originEdited = null;

		}

		indentedRow(context , 30 , 2 , 3);
		if(nk_button_text(context , "Bottom Left")) setOrigin(frame , 0 , 0);
		if(nk_button_text(context , "Bottom Middle")) setOrigin(frame , artboard.width() / 2f , 0);
		if(nk_button_text(context , "Center")) setOrigin(frame , artboard.width() / 2f , artboard.height() / 2f);

		indentedRow(context , 30 , 2 , 1);
		if(nk_button_text(context , editor.currentBrush() == Editor.theSetOriginBrush ? "Click The Artboard To Place It" : "Place By Clicking")) {

			editor.setBrushTo(Editor.theSetOriginBrush);

		}

	}

	private void setOrigin(FrameData frame , float x , float y) {

		editor.eventPush(new SetOriginEvent(frame , Raw.fromFloat(x) , Raw.fromFloat(y)));
		//read the fields from the frame again once the event has moved it
		originEdited = null;

	}

	/**
	 * Begins a row indented by {@code depth} with a column taking the remaining width and a trailing column {@code trailing} pixels wide.
	 */
	private void trailingButtonRow(NkContext context , int depth , int trailing) {

		nk_layout_row_template_begin(context , 25);
		nk_layout_row_template_push_static(context , depth * INDENT);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_push_static(context , trailing);
		nk_layout_row_template_end(context);
		nk_spacer(context);

	}

	/**
	 * Appends whether {@code artboard} is an alias, a frame of an animation, or loose to {@code status} and returns it.
	 */
	private CharSequence artboardStatus(StringBuilder status , Artboard artboard) {

		if(artboard.isShallowCopy()) return status.append("Alias of ").append(project.getSource(artboard).name);

		for(int i = 0 ; i < animations.size() ; i++) {

			int index = animations.get(i).indexOf(artboard);
			if(index != -1) return status.append("Frame ").append(index + 1).append(" of ").append(animations.get(i).name());

		}

		return "Loose";

	}

	/**
	 * Lays out the visual and nonvisual layers of {@code artboard}. The active layer can be changed, and has its options under it.
	 */
	private void layersInspector(NkContext context , MemoryStack stack , Artboard artboard) {

		expandVisualLayers = dropDown(context , 0 , "Visual Layers" , expandVisualLayers);

		if(expandVisualLayers) artboard.forEachVisualLayer(layer -> {

			boolean activeLayer = artboard.isActiveLayer(layer);

			indentedRow(context , 25 , 1 , 1);
			label().append(layer.name).append(" -> Rank ").append(artboard.getLayerRank(layer));
			if(nk_radio_text(context , label , toByte(stack , activeLayer))) {

				editor.eventPush(new SwitchToVisualLayerEvent(artboard , editor.project() , layer));

			}

			if(!activeLayer) return;

			indentedRow(context , 25 , 2 , 3);
			if(nk_button_text(context , "Set Rank")) editor.startMoveLayerRankEvent(layer);
			if(nk_checkbox_text(context , "Hide" , toByte(stack , layer.hiding()))) {

				editor.eventPush(new HideLayerEvent(artboard , artboard.getLayerRank(layer)));

			}

			if(nk_checkbox_text(context , "Lock" , toByte(stack , layer.locked()))) layer.toggleLock();

		});

		expandNonvisualLayers = dropDown(context , 0 , "Nonvisual Layers" , expandNonvisualLayers);

		if(expandNonvisualLayers) artboard.forEachNonVisualLayer(layer -> {

			boolean activeLayer = artboard.isActiveLayer(layer);

			indentedRow(context , 25 , 1 , 1);
			if(nk_radio_text(context , layer.name , toByte(stack , activeLayer))) {

				editor.eventPush(new SwitchToNonVisualLayerEvent(artboard , editor.project() , layer));

			}

			if(!activeLayer) return;

			indentedRow(context , 25 , 2 , 1);
			if(nk_checkbox_text(context , "Hide" , toByte(stack , layer.hiding()))) editor.rendererPost(() -> {

				if(!layer.hiding()) layer.hide(artboard);
				else layer.show(artboard);

			});

		});

	}

	/**
	 * Lays out the shapes and lines of the active layer of {@code artboard} in one list. Each row has a symbol for the kind of object, a
	 * swatch of its colors and a short description; hovering a row outlines its object on the canvas, and clicking it makes the object
	 * active, which shows its options under it. An object picked on the canvas opens the list and scrolls to its row.
	 */
	private void objectsInspector(SCNuklear nuklear , NkContext context , MemoryStack stack , Artboard artboard) {

		Layer layer = artboard.activeLayer();

		LiveObject reveal = editor.objectToReveal();
		boolean revealHere = reveal instanceof Shape asShape ? layer.containsShape(asShape) : reveal instanceof Line asLine && layer.containsLine(asLine);
		if(revealHere) expandObjects = true;

		int shapes = layer.numberShapes() , lines = layer.numberLines();
		expandObjects = dropDown(context , 0 , label().append("Shapes & Lines (").append(shapes + lines).append(')') , expandObjects);
		if(!expandObjects) return;

		if(shapes + lines == 0) {

			indentedRow(context , 20 , 1 , 1);
			nk_text(context , "Draw with the Shapes or Lines brush." , OPTION_TEXT);

		}

		NkRect glyph = NkRect.malloc(stack) , swatch = NkRect.malloc(stack) , row = NkRect.malloc(stack);
		int channels = layer.palette().channelsPerPixel();

		for(int i = 0 ; i < layer.numberShapes() ; i++) {

			Shape shape = layer.shape(i);
			boolean active = editor.activeShape() == shape;
			label().append(shape instanceof Ellipse ? "Ellipse " : "Rectangle ").append(shape.shapeWidth()).append(" x ").append(shape.shapeHeight())
				.append(" at (").append(shape.leftX()).append(", ").append(shape.bottomY()).append(')');

			if(objectRow(context , stack , glyph , swatch , row , artboard , shape , reveal , active , channels)) editor.activeShape(active ? null : shape);
			if(editor.activeShape() == shape) shapeOptions(nuklear , context , stack , artboard , layer , shape);

		}

		for(int i = 0 ; i < layer.numberLines() ; i++) {

			Line line = layer.line(i);
			boolean active = editor.activeLine() == line;
			lineLabel(label() , line);

			if(objectRow(context , stack , glyph , swatch , row , artboard , line , reveal , active , channels)) toggleCurrentLine(editor , line);
			if(editor.activeLine() == line) lineOptions(nuklear , context , artboard , layer , line);

		}

		if(revealHere) editor.revealObject(null);

	}

	/**
	 * Lays out the row of {@code object} using the text in {@link #label}, returning whether it was clicked. If {@code object} is
	 * {@code reveal}, the inspector scrolls to the row next frame.
	 */
	private boolean objectRow(
		NkContext context ,
		MemoryStack stack ,
		NkRect glyph ,
		NkRect swatch ,
		NkRect row ,
		Artboard artboard ,
		LiveObject object ,
		LiveObject reveal ,
		boolean active ,
		int channels
	) {

		nk_layout_row_template_begin(context , OBJECT_ROW_HEIGHT);
		nk_layout_row_template_push_static(context , INDENT);
		nk_layout_row_template_push_static(context , OBJECT_ICON_SIZE);
		nk_layout_row_template_push_static(context , OBJECT_ICON_SIZE);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_end(context);
		nk_spacer(context);

		NkCommandBuffer canvas = nk_window_get_canvas(context);
		NkColor textColor = context.style().text().color();

		nk_widget_bounds(context , glyph);
		nk_spacer(context);
		drawGlyph(canvas , centeredIcon(glyph) , object , textColor);

		nk_widget_bounds(context , swatch);
		nk_spacer(context);
		drawSwatch(canvas , stack , centeredIcon(swatch) , object , textColor , channels , project.paletteSet().shown().palette());

		nk_widget_bounds(context , row);
		if(object == reveal) scrollInspectorTo(context , row.y());
		if(nk_widget_is_hovered(context)) editor.hoveredObject(object , artboard);
		return nk_selectable_text(context , label , OPTION_TEXT , toByte(stack , active));

	}

	//shrinks a cell to a square icon in its middle
	private static NkRect centeredIcon(NkRect cell) {

		float size = Math.min(OBJECT_ICON_SIZE , cell.h()) - 4;
		return cell.set(cell.x() + (cell.w() - size) / 2 , cell.y() + (cell.h() - size) / 2 , size , size);

	}

	//draws a symbol for the kind of object: a box, an oval, a straight line, an arch for bezier lines and an S for curves
	private static void drawGlyph(NkCommandBuffer canvas , NkRect box , LiveObject object , NkColor color) {

		float left = box.x() , top = box.y() , right = left + box.w() , bottom = top + box.h();
		if(object instanceof Rectangle) nk_stroke_rect(canvas , box , 0 , 1.5f , color);
		else if(object instanceof Ellipse) nk_stroke_circle(canvas , box , 1.5f , color);
		else if(object instanceof CurveLine) nk_stroke_curve(canvas , left , bottom , left , top , right , bottom , right , top , 1.5f , color);
		else if(object instanceof BezierLine) nk_stroke_curve(canvas , left , bottom , left , top , right , top , right , bottom , 1.5f , color);
		else nk_stroke_line(canvas , left , bottom , right , top , 1.5f , color);

	}

	/*
	 * Draws a square of an object's colors: a shape's fill inside its border color, or a line's color, outlined so light colors show. A
	 * color drawn from a palette cell is read from the shown palette.
	 */
	private static void drawSwatch(
		NkCommandBuffer canvas ,
		MemoryStack stack ,
		NkRect box ,
		LiveObject object ,
		NkColor outline ,
		int channels ,
		ArtboardPalette shown
	) {

		if(object instanceof Shape asShape) {

			if(asShape.fill()) nk_fill_rect(canvas , box , 0 , colorOf(asShape.fillCell() , asShape.fillColor() , asShape.channels() , shown , stack));
			nk_stroke_rect(canvas , box , 0 , 3 , colorOf(asShape.borderCell() , asShape.borderColor() , asShape.channels() , shown , stack));

		} else if(object instanceof Line asLine) nk_fill_rect(canvas , box , 0 , colorOf(asLine.cell() , asLine.color() , channels , shown , stack));

		nk_stroke_rect(canvas , box , 0 , 1 , outline);

	}

	private static NkColor colorOf(LookupPixel cell , ColorPixel color , int channels , ArtboardPalette shown , MemoryStack stack) {

		if(cell == null) return ColorCustomizer.swatchColor(color , channels , stack);
		int rgba = shown.displayRGBA(cell.unsignedLookupX() , cell.unsignedLookupY());
		return NkColor.malloc(stack).set((byte) (rgba >>> 24) , (byte) (rgba >>> 16) , (byte) (rgba >>> 8) , (byte) rgba);

	}

	/*
	 * Works out the scroll that puts a row a third of the way down the inspector, applied before the inspector is laid out next frame.
	 * The inspector's content region and scroll are read from inside it.
	 */
	private void scrollInspectorTo(NkContext context , float rowY) {

		try(MemoryStack stack = MemoryStack.stackPush()) {

			NkRect region = nk_window_get_content_region(context , NkRect.malloc(stack));
			nk_group_get_scroll(context , "Inspector" , scrollX , scrollY);
			pendingInspectorScroll = (int) Math.max(0 , scrollY[0] + rowY - region.y() - region.h() / 3f);

		}

	}

	/**
	 * Lays out the options of the active shape: its position and size, fill and hide, colors, and Detach and Delete.
	 */
	private void shapeOptions(SCNuklear nuklear , NkContext context , MemoryStack stack , Artboard artboard , Layer layer , Shape shape) {

		int left = shape.leftX() , bottom = shape.bottomY() , width = shape.shapeWidth() , height = shape.shapeHeight();

		indentedRow(context , 30 , 2 , 2);
		int newLeft = nk_propertyi(context , "X" , -99999 , left , 99999 , 1 , 1f);
		int newBottom = nk_propertyi(context , "Y" , -99999 , bottom , 99999 , 1 , 1f);
		indentedRow(context , 30 , 2 , 2);
		int newWidth = nk_propertyi(context , "Width" , 1 , width , 99999 , 1 , 1f);
		int newHeight = nk_propertyi(context , "Height" , 1 , height , 99999 , 1 , 1f);

		if(newLeft != left || newBottom != bottom || newWidth != width || newHeight != height) editor.rendererPost(() -> {

			shape.bounds(newLeft , newBottom , newWidth , newHeight);
			shape.reset(artboard , layer);

		});

		indentedRow(context , 30 , 2 , 2);
		if(nk_checkbox_text(context , "Fill" , toByte(stack , shape.fill()))) editor.rendererPost(() -> {

			shape.toggleFill();
			shape.reset(artboard , layer);

		});

		if(nk_checkbox_text(context , "Hide" , toByte(stack , shape.hide()))) editor.rendererPost(() -> {

			shape.toggleHide();
			shape.reset(artboard , layer);

		});

		indentedRow(context , 30 , 2 , 2);
		if(nk_button_text(context , "Border")) new ChooseColorDialogue(
			nuklear ,
			editor.colorInputsAreHex() ,
			"Border Color" ,
			0.4f , 0.4f ,
			() -> layer.palette().channelsPerPixel() ,
			color -> editor.rendererPost(() -> {

				shape.borderColor(color);
				shape.reset(artboard , layer);

			}) ,
			() -> {}
		);

		if(nk_button_text(context , "Fill Color")) new ChooseColorDialogue(
			nuklear ,
			editor.colorInputsAreHex() ,
			"Fill Color" ,
			0.4f , 0.4f ,
			() -> layer.palette().channelsPerPixel() ,
			color -> editor.rendererPost(() -> {

				shape.fillColor(color);
				shape.fill(true);
				shape.reset(artboard , layer);

			}) ,
			() -> {}
		);

		//palette cells only work in visual layers, whose palette they belong to
		LookupPixel cell = editor.activeCell();
		if(cell != null && artboard.isActiveLayerVisual()) {

			indentedRow(context , 30 , 2 , 2);
			if(nk_button_text(context , "Border Cell")) editor.rendererPost(() -> {

				shape.borderCell(cell);
				shape.reset(artboard , layer);

			});

			if(nk_button_text(context , "Fill Cell")) editor.rendererPost(() -> {

				shape.fillCell(cell);
				shape.fill(true);
				shape.reset(artboard , layer);

			});

		}

		indentedRow(context , 30 , 2 , 2);
		if(nk_button_text(context , "Detach")) editor.pushDetachShapeEvent(artboard , shape);
		if(nk_button_text(context , "Delete")) editor.eventPush(new DeleteShapeEvent(artboard , shape , editor));

	}

	/**
	 * Lays out the options of the active line: its thickness, color and Delete, then the control points of a bezier line or curve.
	 */
	private void lineOptions(SCNuklear nuklear , NkContext context , Artboard artboard , Layer layer , Line line) {

		int previousThickness = line.thickness();
		int newThickness = propertyi(context , 2 , "Thickness" , 1 , previousThickness , 999 , 1 , 1);
		if(newThickness != previousThickness) editor.rendererPost(() -> {

			line.thickness(newThickness);
			line.reset(artboard , layer);

		});

		indentedRow(context , 30 , 2 , 2);

		if(nk_button_text(context , "Color")) new ChooseColorDialogue(
			nuklear,
			editor.colorInputsAreHex(),
			"Line Color",
			.4f, .4f,
			layer::pixelSizeBytes ,
			pixel -> editor.rendererPost(() -> {

				line.color(ChannelBuffer.asChannelBuffer(pixel));
				line.reset(artboard , layer);

			}) ,
			() -> {}
		);

		if(nk_button_text(context , "Delete")) editor.eventPush(new DeleteLineEvent(artboard , line , editor));

		//palette cells only work in visual layers, whose palette they belong to
		LookupPixel cell = editor.activeCell();
		if(cell != null && artboard.isActiveLayerVisual()) {

			indentedRow(context , 30 , 2 , 1);
			if(nk_button_text(context , "Use Active Cell")) editor.rendererPost(() -> {

				line.cell(cell);
				line.reset(artboard , layer);

			});

		}

		if(!(line instanceof PointLine asPoints)) return;

		expandControlPoints = dropDown(context , 2 , label().append("Control Points (").append(asPoints.numberControlPoints()).append(')') , expandControlPoints);
		if(!expandControlPoints) return;

		for(int i = 0 ; i < asPoints.numberControlPoints() ; i++) {

			Vector2f next = asPoints.controlPoint(i);
			int index = i;

			indentedRow(context , 25 , 3 , 3);
			nk_text(context , label().append(i).append(") ").append((int)next.x()).append(", ").append((int)next.y()) , TEXT_LEFT|TEXT_MIDDLE);
			if(nk_button_text(context , "Delete")) editor.eventPush(new DeleteControlPointEvent(artboard , asPoints , index));
			if(nk_button_text(context , "Rearrange")) editor.startReorderControlPoint(artboard , asPoints , index);

		}

	}

	/**
	 * Appends a description of {@code line} to {@code name} and returns it: its kind, its endpoints or number of points, and its thickness
	 * if more than one pixel.
	 */
	private static StringBuilder lineLabel(StringBuilder name , Line line) {

		if(line instanceof PointLine asPoints) {

			name.append(line instanceof CurveLine ? "Curve, " : "Bezier, ").append(asPoints.numberControlPoints() + 2).append(" points from (");

		} else name.append("Line (");

		name.append(line.endpoint1X()).append(", ").append(line.endpoint1Y()).append(") to (").append(line.endpoint2X()).append(", ").append(line.endpoint2Y()).append(')');
		if(line.thickness() > 1) name.append(", ").append(line.thickness()).append(" px");
		return name;

	}

	/**
	 * Lays out a tile set's details and operations. Its tiles are worked on in the tile set panel.
	 */
	private void tileSetInspector(NkContext context , TileSet tileSet) {

		nk_layout_row_dynamic(context , 20 , 1);
		StringBuilder details = label().append(tileSet.numberTiles()).append(" tiles");
		if(tileSet.cellWidth() != 0) details.append(", cells ").append(tileSet.cellWidth()).append(" x ").append(tileSet.cellHeight());
		nk_text(context , details , OPTION_TEXT);

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Open Tile Set Editor")) {

			project.currentTileSet(tileSet);
			if(!editor.isTileSetPanelShowing()) editor.toggleTileSetPanel();

		}

		if(nk_button_text(context , "Delete")) editor.eventPush(new DeleteTileSetEvent(project , tileSet));

	}

	/**
	 * Lays out an animation's details and operations.
	 */
	private void animationInspector(NkContext context , MemoryStack stack , Animation animation) {

		nk_layout_row_dynamic(context , 20 , 1);
		nk_text(
			context ,
			animation.isEmpty() ?
				"No frames" :
				label().append(animation.numberFrames()).append(" frames of ").append(animation.frameWidth()).append(" x ").append(animation.frameHeight()) ,
			OPTION_TEXT
		);

		boolean appended = project.isAppendedToTopRow(animation);
		nk_layout_row_dynamic(context , 20 , 1);
		if(nk_checkbox_text(context , "Append To Top Row" , toByte(stack , appended))) {

			project.setAppendedToTopRow(animation , !appended);
			project.arrangeArtboards();

		}

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Open Animation Panel")) {

			project.currentAnimation(animation);
			if(!editor.isAnimationPanelShowing()) editor.toggleAnimationPanel();

		}

		if(nk_button_text(context , "Delete")) {

			project.currentAnimation(animation);
			//deferred so the animation list isn't changed while the tree is laid out
			CSSSProject deleteFrom = project;
			Engine.THE_TEMPORAL.onTrue(() -> true , deleteFrom::deleteAnimation);

		}

	}

	/**
	 * Lays out a visual layer prototype's operations.
	 */
	private void visualLayerInspector(SCNuklear nuklear , NkContext context , VisualLayerPrototype layer) {

		nk_layout_row_dynamic(context , 30 , 1);
		if(!nk_button_text(context , "Delete")) return;

		if(project.numberVisualLayers() == 1) new NotificationBox(
			"Cannot Delete Layer" ,
			"You cannot delete this layer because at least one visual layer must always be present." ,
			nuklear
		);
		else new ConfirmationBox(
			nuklear ,
			"Sure?" ,
			"Are You Sure You Want To Delete " + layer.name() + "? This will remove this layer from every artboard." ,
			0.4f ,
			0.4f ,
			() -> editor.rendererPost(() -> editor.project().deleteVisualLayer(layer)) ,
			() -> {}
		);

	}

	/**
	 * Lays out a layer type's definition, its colors and opacity, which can be changed, a scalar layer type's range, which can be changed
	 * while every stored value fits it, the Find Values preview, a button opening the overlap tester, and a button deleting it.
	 */
	private void nonvisualLayerInspector(SCNuklear nuklear , NkContext context , MemoryStack stack , NonVisualLayerPrototype layer) {

		float width = inspectorUI.positioner.width() - 30;
		NVQWidgets.note(context , 20 , label().append(layer.UIString()));

		switch(layer.kind()) {

			case ENUMERATED -> NVQWidgets.note(context , 40 , label().append("Colors are set on the values of enumeration ").append(layer.enumeration().name()).append('.'));
			case FLAGS -> {

				List<NonVisualLayerPrototype.FlagBit> bits = layer.bits();
				for(int i = 0 ; i < bits.size() ; i++) {

					NonVisualLayerPrototype.FlagBit bit = bits.get(i);
					indentedRow(context , 25 , 1 , 2);
					nk_text(context , label().append("Bit ").append(bit.bit()).append(": ").append(bit.name()) , TEXT_LEFT|TEXT_CENTERED);
					int color = NVQWidgets.color(context , stack , bit.color() , width);
					if(color != bit.color()) {

						List<NonVisualLayerPrototype.FlagBit> changed = new ArrayList<>(bits);
						changed.set(i , new NonVisualLayerPrototype.FlagBit(bit.bit() , bit.name() , color));
						layer.bits(changed);
						editor.rendererPost(layer::refreshDisplay);
						break;

					}

				}

				nk_layout_row_dynamic(context , 30 , 1);
				if(nk_button_text(context , "Edit Bits")) editor.startEditFlagBits(layer);

			}

			case SCALAR -> scalarInspector(context , stack , layer , width);

		}

		nk_layout_row_dynamic(context , 25 , 1);
		nk_text(context , "Opacity over the art:" , TEXT_LEFT|TEXT_CENTERED);
		nk_layout_row_dynamic(context , 25 , 1);
		FloatBuffer opacity = stack.floats(layer.opacity());
		if(nk_slider_float(context , 0f , opacity , 1f , 0.05f)) {

			layer.opacity(opacity.get(0));
			editor.rendererPost(layer::refreshDisplay);

		}

		//NVQ query previews: the values matching a condition on the current artboard, and masks placed against each other
		expandFindValues = dropDown(context , 0 , "Find Values" , expandFindValues);
		if(expandFindValues) conditionHighlight.layout(context , stack , project , layer);
		nk_layout_row_dynamic(context , 30 , 1);
		if(nk_button_text(context , "Overlap Tester")) editor.startOverlapTester(layer);

		nk_layout_row_dynamic(context , 30 , 1);
		if(nk_button_text(context , "Delete")) new ConfirmationBox(
			nuklear ,
			"Sure?" ,
			"Are You Sure You Want To Delete " + layer.name() + "? This will remove this layer from every artboard." ,
			0.4f ,
			0.4f ,
			() -> editor.rendererPost(() -> editor.project().deleteNonVisualLayer(layer)) ,
			() -> {}
		);

	}

	/**
	 * Lays out a scalar layer type's gradient colors and its range, which is applied only if every stored value fits.
	 */
	private void scalarInspector(NkContext context , MemoryStack stack , NonVisualLayerPrototype layer , float width) {

		indentedRow(context , 25 , 1 , 4);
		nk_text(context , "Low:" , TEXT_LEFT|TEXT_CENTERED);
		int low = NVQWidgets.color(context , stack , layer.lowColor() , width);
		nk_text(context , "High:" , TEXT_LEFT|TEXT_CENTERED);
		int high = NVQWidgets.color(context , stack , layer.highColor() , width);
		if(low != layer.lowColor() || high != layer.highColor()) {

			layer.gradient(low , high);
			editor.rendererPost(layer::refreshDisplay);

		}

		if(rangeEdited != layer) {

			rangeEdited = layer;
			rangeLimited = layer.hasRange();
			rangeMin = layer.min();
			rangeMax = layer.max();
			rangeProblem = null;

		}

		nk_layout_row_dynamic(context , 25 , 1);
		if(nk_checkbox_text(context , "Limit Range" , toByte(stack , rangeLimited))) rangeLimited = !rangeLimited;
		if(rangeLimited) {

			double lowest = layer.lowest() , highest = layer.highest();
			nk_layout_row_dynamic(context , 25 , 2);
			rangeMin = Math.rint(nk_propertyd(context , "#Min:" , lowest , Math.clamp(rangeMin , lowest , highest) , highest , 1 , 1f));
			rangeMax = Math.rint(nk_propertyd(context , "#Max:" , lowest , Math.clamp(rangeMax , lowest , highest) , highest , 1 , 1f));

		}

		boolean changed = rangeLimited != layer.hasRange() || rangeLimited && (rangeMin != layer.min() || rangeMax != layer.max());
		if(changed) {

			nk_layout_row_dynamic(context , 30 , 1);
			if(nk_button_text(context , "Apply Range")) {

				long min = rangeLimited ? (long) rangeMin : layer.lowest() , max = rangeLimited ? (long) rangeMax : layer.highest();
				int outside = min > max ? 0 : layer.countValuesOutside(project , min , max);
				if(min > max) rangeProblem = "The minimum is above the maximum.";
				else if(outside > 0) rangeProblem = outside + (outside == 1 ? " texel holds" : " texels hold") + " a value outside this range.";
				else {

					layer.range(rangeLimited , min , max);
					project.nonVisualSchema().changed();
					editor.rendererPost(layer::refreshDisplay);
					rangeProblem = null;

				}

			}

		}

		if(rangeProblem != null) NVQWidgets.problem(context , stack , rangeProblem);

	}

	/**
	 * Lays out a tag type's definition and a button deleting it, and every tag of it.
	 */
	private void tagTypeInspector(SCNuklear nuklear , NkContext context , TagTypeDefinition type) {

		switch(type.payloadKind()) {

			case NONE -> NVQWidgets.note(context , 20 , "No payload: the tag is on an artboard or not.");
			case INTEGER -> {

				if(type.hasRange()) NVQWidgets.note(context , 20 , label().append("Integer payload from ").append(type.min()).append(" to ").append(type.max()));
				else NVQWidgets.note(context , 20 , "Integer payload");

			}

			case NAMED -> NVQWidgets.note(context , 20 , label().append("Payload from enumeration ").append(type.enumeration().name()));

		}

		nk_layout_row_dynamic(context , 30 , 1);
		if(nk_button_text(context , "Delete")) new ConfirmationBox(
			nuklear ,
			"Sure?" ,
			"Are You Sure You Want To Delete " + type.name() + "? This will remove its tags from every artboard." ,
			0.4f ,
			0.4f ,
			() -> editor.project().deleteTagType(type) ,
			() -> {}
		);

	}

	/**
	 * Lays out an enumeration's values, whose colors can be changed here, and buttons editing and deleting it.
	 */
	private void enumerationInspector(NkContext context , MemoryStack stack , NVQEnumeration enumeration) {

		float width = inspectorUI.positioner.width() - 30;
		List<NVQEnumeration.Entry> entries = enumeration.entries();
		for(int i = 0 ; i < entries.size() ; i++) {

			NVQEnumeration.Entry entry = entries.get(i);
			indentedRow(context , 25 , 1 , 2);
			nk_text(context , label().append(entry.value()).append(": ").append(entry.name()) , TEXT_LEFT|TEXT_CENTERED);
			int color = NVQWidgets.color(context , stack , entry.color() , width);
			if(color != entry.color()) {

				List<NVQEnumeration.Entry> changed = new ArrayList<>(entries);
				changed.set(i , new NVQEnumeration.Entry(entry.value() , entry.name() , color));
				project.nonVisualSchema().editEnumeration(enumeration , changed);
				editor.rendererPost(() -> project.nonVisualSchema().layerTypes().forEach(NonVisualLayerPrototype::refreshDisplay));
				break;

			}

		}

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Edit")) editor.startEnumerationMenu(enumeration);
		String user = project.nonVisualSchema().usersOf(enumeration);
		if(nk_button_text(context , "Delete") && user == null) project.nonVisualSchema().removeEnumeration(enumeration);
		if(user != null) NVQWidgets.note(context , 40 , label().append("Used by ").append(user).append(", so it can't be deleted."));

	}

	/**
	 * Lays out a text note's operations.
	 */
	private void textNoteInspector(NkContext context , TextNote note) {

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Edit")) editor.startEditTextNote(note);
		if(nk_button_text(context , "Move")) editor.moveTextNote(note);

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , note.hidden() ? "Show" : "Hide")) editor.eventPush(new HideTextNoteEvent(note , !note.hidden()));
		if(nk_button_text(context , "Delete")) {

			editor.eventPush(new RemoveTextNoteEvent(project , note));
			selected = null;

		}

	}

	/**
	 * Appends a note's name to {@code name} and returns it: the start of its first line, since long text can crash some Nuklear functions.
	 */
	private static StringBuilder appendTextNoteName(StringBuilder name , TextNote note) {

		String text = note.settings().text();
		int lineEnd = text.indexOf('\n');
		int end = Math.min(lineEnd == -1 ? text.length() : lineEnd , 16);

		if(text.isBlank()) name.append("(blank)");
		else name.append(text , 0 , end).append(end < text.length() ? "..." : "");

		return note.hidden() ? name.append(" (hidden)") : name;

	}

	/*
	 * Rendering
	 */

	/**
	 * Renders the thumbnails of the artboards visible in the tree, and the inspector's thumbnail of the current artboard. Call before the UI
	 * is rendered, so the images are up to date when Nuklear draws them.
	 */
	@RenderThreadOnly public void renderThumbnails() {

		Artboard inspected = inspectorArtboard;
		thumbnails.update(inspected);

		if(inspected == null || inspected.isFreed()) return;

		FramePreviewTarget.fitProjection(
			inspected ,
			INSPECTOR_THUMBNAIL_SIZE ,
			INSPECTOR_THUMBNAIL_SIZE ,
			1f ,
			0 ,
			0 ,
			inspectorProjection
		);

		inspectorThumbnail.begin(INSPECTOR_THUMBNAIL_SIZE , INSPECTOR_THUMBNAIL_SIZE);
		inspected.renderTo(inspectorProjection);
		inspectorThumbnail.end();

	}

	/**
	 * Returns whether the user is typing in this panel's filter field, during which keyboard shortcuts shouldn't run.
	 *
	 * @return {@code true} if the filter field has the keyboard.
	 */
	public boolean typingInFilter() {

		return typingInFilter;

	}

	/**
	 * Returns the x position of the left side of this panel.
	 *
	 * @return Left x position of this panel.
	 */
	public int leftX() {

		return ui.positioner.leftX();

	}

	/**
	 * Returns the x position of the right side of this panel.
	 *
	 * @return Right x position of this panel.
	 */
	public int rightX() {

		return ui.positioner.rightX();

	}

	/**
	 * Returns whether the inspector's window is minimized, leaving the bottom of the column empty. Updated once per frame by
	 * {@link #updateWindows()}; kept as it was while there is no project.
	 *
	 * @return {@code true} if the inspector is minimized.
	 */
	public boolean inspectorMinimized() {

		return !inspectorExpanded;

	}

	/**
	 * Returns the y position of the bottom of this panel, where the inspector ends while the tree's window is expanded. Minimizing either
	 * window doesn't move it, so the panels placed against it stay put.
	 *
	 * @return Bottom y position of this panel.
	 */
	public int bottomY() {

		return ui.positioner.topY() + ui.positioner.height() + inspectorUI.positioner.height();

	}

	/*
	 * Layout helpers
	 */

	/**
	 * Begins a row indented by {@code depth} levels with {@code columns} columns of equal width after the indent.
	 */
	private void indentedRow(NkContext context , int height , int depth , int columns) {

		nk_layout_row_template_begin(context , height);
		if(depth > 0) nk_layout_row_template_push_static(context , depth * INDENT);
		for(int i = 0 ; i < columns ; i++) nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_end(context);
		if(depth > 0) nk_spacer(context);

	}

	/**
	 * Lays out the header of a collapsible part of the inspector, returning whether it is expanded afterward.
	 */
	private boolean dropDown(NkContext context , int depth , CharSequence text , boolean expanded) {

		indentedRow(context , 30 , depth , 1);
		if(nk_selectable_symbol_text(context , toMenuSymbol(expanded) , text , TEXT_MIDDLE , asByte(expanded))) expanded = !expanded;
		return expanded;

	}

	private int propertyi(NkContext context , int depth , String text , int min , int current , int max , int step , float incPerPixel) {

		indentedRow(context , 30 , depth , 1);
		return nk_propertyi(context , text , min , current , max , step , incPerPixel);

	}

	/**
	 * Empties the shared label builder and returns it.
	 */
	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

	private static NkColor yellow(MemoryStack stack) {

		return NkColor.malloc(stack).set((byte)0xee , (byte)0xee , (byte)0x0 , (byte)0xff);

	}

	private void toggleCurrentLine(Editor editor , Line line) {

		Line active = editor.activeLine();
		if(active == line) editor.activeLine(null);
		else editor.activeLine(line);

	}

	/**
	 * Frees the tree view state and the filter field's buffers.
	 */
	public void shutDown() {

		treeView.free();
		memFree(filterBuffer);
		memFree(filterLength);

	}
}
