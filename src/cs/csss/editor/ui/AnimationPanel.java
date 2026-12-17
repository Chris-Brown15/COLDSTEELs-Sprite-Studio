package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.NK_SYMBOL_TRIANGLE_RIGHT;
import static org.lwjgl.nuklear.Nuklear.NK_SYMBOL_RECT_SOLID;
import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_static;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_end;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_label_colored_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_button_symbol;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_BORDER;
import static org.lwjgl.nuklear.Nuklear.nk_group_end;
import static org.lwjgl.nuklear.Nuklear.nk_check_label;
import static org.lwjgl.nuklear.Nuklear.nk_propertyf;
import static org.lwjgl.nuklear.Nuklear.nk_progress;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_image;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_mouse_clicked;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_NO_SCROLLBAR;
import static org.lwjgl.nuklear.Nuklear.NK_EDIT_ACTIVE;
import static org.lwjgl.nuklear.Nuklear.NK_EDIT_FIELD;
import static org.lwjgl.nuklear.Nuklear.nk_edit_string;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memCallocInt;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static cs.csss.ui.utils.UIUtils.toByte;
import static sc.core.ui.SCUIConstants.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;

import org.joml.Matrix4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.system.MemoryStack;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.editor.event.ModifyArtboardInAnimationStatusEvent;
import cs.csss.engine.Engine;
import cs.csss.ui.menus.ConfirmationBox;
import cs.csss.ui.menus.Dialogue;
import cs.csss.project.Animation;
import cs.csss.project.AnimationFrame;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.ui.elements.UIAttachedElement;
import sc.core.SCShutDown;
import sc.core.ui.SCElements.SCUI.SCLayout.SCGroup;
import sc.core.ui.SCElements.SCUI.SCRow;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * This panel is used to pick and modify animations. It has more state than others because it also renders the frames of the current
 * animation: the current frame into a large preview, and every frame into a thumbnail. From left to right it holds the project's animations,
 * then the preview with playback controls and a filmstrip of the frames under it, then an inspector for the current animation and the
 * selected frame.
 *
 * <p>
 * 	While this panel is showing, the only usable brush is {@link Editor#theAddFrameBrush the add frame brush}, so clicking artboards adds
 * 	them to the current animation. Because nothing can be drawn on artboards meanwhile, thumbnails are only rebuilt when the panel opens or
 * 	when the current animation or its list of frames changes.
 * </p>
 *
 * @author Chris Brown
 *
 */
public class AnimationPanel implements SCShutDown {

	private static final int textOptions = TEXT_LEFT|TEXT_CENTERED;

	//sizes in pixels of parts of the middle column. Thumbnails are square and drawn one texel per pixel
	private static final int
		THUMBNAIL_SIZE = 64 ,
		FRAME_LABEL_HEIGHT = 20 ,
		TRANSPORT_HEIGHT = 30 ,
		SCRUB_HEIGHT = 18 ,
		//room for a row of thumbnails, a row of labels, the group's padding and its horizontal scrollbar
		FILMSTRIP_HEIGHT = THUMBNAIL_SIZE + FRAME_LABEL_HEIGHT + 44;

	private static final int MAX_FILTER_LENGTH = 64;

	private final SCNuklear nuklear;
	private SCUserInterface ui;

	//the animations list: the animations matching the filter, best match first, or alphabetical when there is no filter
	private final ArrayList<Animation> listedAnimations = new ArrayList<>();
	private CSSSProject listedProject = null;
	private int listedCount = -1 , listedChecksum = 0;
	private String filter = "";
	private boolean listStale = true;
	private final ByteBuffer filterBuffer = memCalloc(MAX_FILTER_LENGTH + 1);
	private final IntBuffer filterLength = memCallocInt(1);
	private final byte[] previousFilter = new byte[MAX_FILTER_LENGTH + 1];
	private int previousFilterLength = 0;
	//whether the filter field has the keyboard, so typing in it doesn't also trigger hotkeys
	private volatile boolean typingInFilter = false;
	private boolean buffersFreed = false;

	private CSSSProject project;

	private boolean show = false;

	private SCRow sections;

	private int framePanelX , framePanelY , framePanelWidth , framePanelHeight;

	//controls the zoom and translations of the object within the ui panel. A zoom of 1 fits the frame in the preview; larger zooms out
	private volatile float zoom = 1f , xTranslation = 0, yTranslation = 0;

	//the current frame is drawn into this texture, which Nuklear draws as an image, so popups are layered over the preview
	private final FramePreviewTarget preview = new FramePreviewTarget();
	//size of the image widget, set by the layout and read by the renderer
	private volatile int previewWidth = 0 , previewHeight = 0;
	private final Matrix4f previewProjection = new Matrix4f();

	/*
	 * Thumbnails of the current animation's frames. The targets are reused between rebuilds, so their texture IDs stay valid for the layout,
	 * which reads the published array of IDs. The boards record what the thumbnails were built from, to tell when they're out of date.
	 */
	private final ArrayList<FramePreviewTarget> thumbnailTargets = new ArrayList<>();
	private volatile int[] thumbnails = new int[0];
	private Animation thumbnailsAnimation = null;
	private Artboard[] thumbnailBoards = new Artboard[0];
	private volatile boolean thumbnailsStale = true;

	//size the sections' heights were last worked out for
	private int sectionsWidth = -1 , sectionsHeight = -1;

	//the current animation's tags over time, under the scrub bar
	private final TagTimeline tagTimeline;

	/**
	 * Creates the animation panel.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param slot the space between the side panels this panel fills, shared with the tile panels
	 */
	public AnimationPanel(Editor editor , SCNuklear nuklear , PanelSlot slot) {

		ui = new SCUserInterface(nuklear , "Animation Viewer" , 0.203f , 0.42f , 0.594f , 0.552f) {

			/*
			 * STEEL brings every hovered UI to the front when the mouse is clicked, in the order the UIs are laid out. Dialogues open over
			 * this panel, so on the frame the mouse is pressed in one, this panel would jump above it just before it lays out, making the
			 * dialogue read only for that frame. Text fields only activate on the frame the mouse is pressed, so they never could be.
			 */
			@Override public boolean hovered() {

				return super.hovered() && Dialogue.numberOpenDialogues() == 0;

			}

		};

		nuklear.removeUserInterface(ui);

		ui.flags = UI_TITLED|UI_BORDERED|UI_UNSCROLLABLE;

		/*
		 * Fills the space between the brush strip and the right side panel, down to the bottom of the right side panel, so it meets the rest
		 * of the UI without gaps. Its top is just below the color panel unless the user dragged it. Read each frame, before the panel is laid
		 * out.
		 */
		slot.attach(ui);

		this.nuklear = nuklear;
		tagTimeline = new TagTimeline(editor);

		project = editor.project();

		//hack to set current project every frame
		ui.attachedLayout((_) -> {

			project = editor.project();

			//the sections are sized from the panel, which changes size with the panels around it
			if(ui.positioner.width() != sectionsWidth || ui.positioner.height() != sectionsHeight) {

				sectionsWidth = ui.positioner.width();
				sectionsHeight = ui.positioner.height();
				sections.computeValues();

			}

		});

		//the animations, the preview with its controls and the filmstrip, then the inspector
		sections = ui.new SCRow(.96f);
		sections.pushWidth(0.17f);
		sections.pushWidth(0.53f);
		sections.pushWidth(0.30f);

		/*
		 * Animations
		 */

		SCGroup animationsGroup = sections.new SCGroup("Animations");
		animationsGroup.ui.flags = UI_TITLED|UI_BORDERED;
		animationsGroup.ui.attachedLayout((context) -> layoutAnimations(editor , context));

		/*
		 * Preview, playback controls and filmstrip
		 */

		//a raw group, since its rows are sized from the space it gets
		new UIAttachedElement(sections , () -> {

			NkContext context = nuklear.context();
			if(!nk_group_begin(context , "UNSEEN IDENTIFIER FOR SAFETY" , NK_WINDOW_BORDER|NK_WINDOW_NO_SCROLLBAR)) return;
			layoutPlayback(context);
			nk_group_end(context);

		});

		/*
		 * Inspector
		 */

		SCGroup inspectorGroup = sections.new SCGroup("Inspector");
		inspectorGroup.ui.flags = UI_TITLED|UI_BORDERED;
		inspectorGroup.ui.attachedLayout((context) -> layoutInspector(editor , context));

	}

	/**
	 * Returns the panel's user interface, which the panel slot resizes.
	 *
	 * @return The panel's user interface.
	 */
	public SCUserInterface ui() {

		return ui;

	}

	/**
	 * Lists the project's animations, any of which can be clicked to make it current, with a button to delete the current one. New animations
	 * are made from the File or Project panels.
	 */
	private void layoutAnimations(Editor editor , NkContext context) {

		if(project == null) {

			typingInFilter = false;
			return;

		}

		try(MemoryStack stack = MemoryStack.stackPush()) {

			layoutFilter(context);
			refreshListedAnimations();

			//renames or deletes the current animation
			Animation current = animation();
			if(current != null) {

				nk_layout_row_dynamic(context , 30 , 2);
				if(nk_button_text(context , "Rename")) editor.startRenameAnimation(current);

				//asks first, so a slip while reaching for Rename doesn't lose the animation
				if(nk_button_text(context , "Delete")) new ConfirmationBox(
					nuklear ,
					"Sure?" ,
					"Are you sure you want to delete " + current.name() + "? This cannot be undone." ,
					0.4f ,
					0.4f ,
					"OK" ,
					() -> {

						CSSSProject deleteFrom = project;
						//deferred so the animation list isn't changed while it is being laid out; it may be gone by then
						Engine.THE_TEMPORAL.onTrue(() -> true , () -> editor.rendererPost(() -> {

							for(Iterator<Animation> animations = deleteFrom.animations() ; animations.hasNext() ; ) {

								if(animations.next() == current) {

									deleteFrom.removeAnimation(current);
									return;

								}

							}

						}));

					} ,
					() -> {}
				);

			}

			if(project.numberAnimations() == 0) {

				nk_layout_row_dynamic(context , 20 , 1);
				nk_text(context , "No animations yet." , textOptions);

			} else if(listedAnimations.isEmpty()) {

				nk_layout_row_dynamic(context , 20 , 1);
				nk_text(context , "No matching animations." , textOptions);

			}

			for(int i = 0 ; i < listedAnimations.size() ; i++) {

				Animation x = listedAnimations.get(i);
				boolean isCurrent = x == animation();

				nk_layout_row_dynamic(context , 25 , 1);
				//clicking the current animation leaves it current rather than deselecting it
				if(nk_selectable_text(context , x.name() , textOptions , toByte(stack , isCurrent)) && !isCurrent) {

					Animation previous = animation();
					if(previous != null && previous.playing()) previous.pause();
					project.currentAnimation(x);

				}

			}

		}

	}

	/**
	 * Lays out the field that filters the listed animations by name, with an X that clears it.
	 */
	private void layoutFilter(NkContext context) {

		nk_layout_row_template_begin(context , 26);
		nk_layout_row_template_push_static(context , 40);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_push_static(context , 26);
		nk_layout_row_template_end(context);

		nk_text(context , "Filter" , textOptions);
		int state = nk_edit_string(context , NK_EDIT_FIELD , filterBuffer , filterLength , MAX_FILTER_LENGTH + 1 , SCNuklear.NO_FILTER);
		typingInFilter = (state & NK_EDIT_ACTIVE) != 0;

		if(nk_button_text(context , "X")) filterLength.put(0 , 0);

	}

	/**
	 * Rebuilds the list of animations to show if the project, its animations or the filter changed since it was last built.
	 */
	private void refreshListedAnimations() {

		readFilter();

		int count = project.numberAnimations();
		int checksum = 0;
		for(Iterator<Animation> animations = project.animations() ; animations.hasNext() ; ) checksum += System.identityHashCode(animations.next());

		if(project == listedProject && count == listedCount && checksum == listedChecksum && !listStale) return;

		listedProject = project;
		listedCount = count;
		listedChecksum = checksum;
		listStale = false;

		listedAnimations.clear();

		for(Iterator<Animation> animations = project.animations() ; animations.hasNext() ; ) {

			Animation x = animations.next();
			if(filter.isEmpty() || x.name().toLowerCase(Locale.ROOT).contains(filter)) listedAnimations.add(x);

		}

		listedAnimations.sort(AnimationPanel::compareNames);

	}

	private static int compareNames(Animation a , Animation b) {

		int result = String.CASE_INSENSITIVE_ORDER.compare(a.name() , b.name());
		return result != 0 ? result : a.name().compareTo(b.name());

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
		listStale = true;

	}

	/**
	 * Returns whether the user is typing in this panel's filter field, during which keyboard shortcuts shouldn't run.
	 *
	 * @return {@code true} if the filter field has the keyboard.
	 */
	public boolean typingInFilter() {

		return show && typingInFilter;

	}

	/**
	 * Lays out the middle column: the preview of the current frame, the playback buttons, a bar showing and scrubbing through the
	 * animation's time, and the filmstrip of frames.
	 */
	private void layoutPlayback(NkContext context) {

		Animation animation = animation();

		try(MemoryStack stack = MemoryStack.stackPush()) {

			//the preview takes whatever height the fixed size rows below it leave; the tag timeline is two rows when it shows
			NkRect region = nk_window_get_content_region(context , NkRect.malloc(stack));
			float spacing = context.style().window().spacing().y();
			int timeline = animation != null ? tagTimeline.height(animation) : 0;
			float previewRowHeight = Math.max(
				40 ,
				region.h() - TRANSPORT_HEIGHT - SCRUB_HEIGHT - FILMSTRIP_HEIGHT - 3 * spacing - 4 - (timeline > 0 ? timeline + 2 * spacing : 0)
			);

			nk_layout_row_dynamic(context , previewRowHeight , 1);

			//the preview texture is sized to the image widget, so it is drawn one texel per pixel
			NkRect bounds = nk_widget_bounds(context , NkRect.malloc(stack));
			framePanelX = (int) bounds.x();
			framePanelY = (int) bounds.y();
			framePanelWidth = previewWidth = (int) bounds.w();
			framePanelHeight = previewHeight = (int) bounds.h();

			int texture = preview.texture();
			if(texture != 0 && animation != null && !animation.isEmpty()) {

				nk_image(context , nk_image_id(texture , NkImage.malloc(stack)));

			} else nk_spacer(context);

			if(animation == null) return;

			layoutTransport(context , animation);

			//the bar fills with the time into the animation. Clicking or dragging it pauses on the frame at that time
			nk_layout_row_dynamic(context , SCRUB_HEIGHT , 1);
			long total = (long) animation.totalTime();
			if(total > 0) {

				PointerBuffer scrub = stack.pointers((long) Math.min(animation.elapsedTime() , total));
				if(nk_progress(context , scrub , total , true)) selectFrame(animation , animation.frameIndexAt(scrub.get(0)));

			} else nk_spacer(context);

			if(timeline > 0) tagTimeline.layout(context , stack , animation);

			nk_layout_row_dynamic(context , FILMSTRIP_HEIGHT , 1);
			if(nk_group_begin(context , "Filmstrip" , NK_WINDOW_BORDER)) {

				layoutFilmstrip(context , stack , animation);
				nk_group_end(context);

			}

		}

	}

	/**
	 * Lays out the first, previous, play, next and last buttons, the frame counter and the button resetting the preview's zoom and position.
	 */
	private void layoutTransport(NkContext context , Animation animation) {

		int number = animation.numberFrames() , current = animation.currentFrameIndex();

		nk_layout_row_template_begin(context , TRANSPORT_HEIGHT);
		for(int i = 0 ; i < 5 ; i++) nk_layout_row_template_push_static(context , TRANSPORT_HEIGHT);
		nk_layout_row_template_push_static(context , 60);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_end(context);

		//stepping wraps around, like playback does
		if(nk_button_text(context , "|<") && number > 0) selectFrame(animation , 0);
		if(nk_button_text(context , "<") && number > 0) selectFrame(animation , (current - 1 + number) % number);
		if(nk_button_symbol(context , animation.playing() ? NK_SYMBOL_RECT_SOLID : NK_SYMBOL_TRIANGLE_RIGHT)) togglePlay();
		if(nk_button_text(context , ">") && number > 0) selectFrame(animation , (current + 1) % number);
		if(nk_button_text(context , ">|") && number > 0) selectFrame(animation , number - 1);

		nk_text(context , number == 0 ? "0 / 0" : (current + 1) + " / " + number , TEXT_CENTERED|TEXT_MIDDLE);

		if(nk_button_text(context , "Reset View")) {

			zoom = 1f ; xTranslation = yTranslation = 0;

		}

	}

	/**
	 * Lays out a thumbnail of every frame in one row, with each frame's number and length under it. Clicking either selects the frame.
	 */
	private void layoutFilmstrip(NkContext context , MemoryStack stack , Animation animation) {

		int number = animation.numberFrames();

		if(number == 0) {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "No frames. Click artboards to add them.");
			return;

		}

		int[] textures = thumbnails;
		int current = animation.currentFrameIndex();

		//one row is as wide as all the frames, so the group scrolls sideways
		nk_layout_row_static(context , THUMBNAIL_SIZE , THUMBNAIL_SIZE , number);
		for(int i = 0 ; i < number ; i++) {

			NkRect bounds = nk_widget_bounds(context , NkRect.malloc(stack));
			//must be asked before the widget is laid out
			boolean clicked = nk_widget_is_mouse_clicked(context , NK_BUTTON_LEFT);

			//until the thumbnails are rebuilt for a changed list of frames, a frame may have none
			if(i < textures.length && textures[i] != 0) nk_image(context , nk_image_id(textures[i] , NkImage.malloc(stack)));
			else nk_spacer(context);

			if(i == current) nk_stroke_rect(
				nk_window_get_canvas(context) ,
				bounds ,
				0 ,
				2 ,
				NkColor.malloc(stack).set((byte) 0xe0 , (byte) 0xe0 , (byte) 0xe0 , (byte) 0xff)
			);

			if(clicked) selectFrame(animation , i);

		}

		nk_layout_row_static(context , FRAME_LABEL_HEIGHT , THUMBNAIL_SIZE , number);
		for(int i = 0 ; i < number ; i++) {

			if(nk_selectable_text(context , frameLabel(animation , i) , TEXT_CENTERED|TEXT_MIDDLE , toByte(stack , i == current))) {

				selectFrame(animation , i);

			}

		}

	}

	/**
	 * Returns a frame's number and length, like {@code 5: 88ms}, with a {@code *} if the frame has its own length. A turned off frame
	 * reads {@code off} instead of {@code 0ms}.
	 */
	private String frameLabel(Animation animation , int index) {

		AnimationFrame frame = animation.getFrame(index);
		String length = frame.time() > 0 ? Math.round(frame.time()) + "ms" : "off";
		return (index + 1) + ": " + length + (hasOwnLength(animation , frame) ? "*" : "");

	}

	/**
	 * Lays out the defaults of the current animation, then the settings and actions of its selected frame.
	 */
	private void layoutInspector(Editor editor , NkContext context) {

		if(project == null) return;

		Animation animation = animation();

		if(animation == null) {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "Select or create an animation in the Animations list.");
			return;

		}

		try(MemoryStack stack = MemoryStack.stackPush()) {

			/*
			 * The animation
			 */

			nk_layout_row_dynamic(context , 20 , 1);
			nk_text(context , "Animation: " + animation.name() , textOptions);

			nk_layout_row_dynamic(context , 20 , 1);
			nk_text(
				context ,
				animation.isEmpty() ?
					"No frames" :
					animation.frameWidth() + "x" + animation.frameHeight() + ", " + animation.numberFrames() + " frames, " +
					Math.round(animation.totalTime()) + " ms" ,
				textOptions
			);

			//read from the animation every frame, so this follows whichever animation is current
			nk_layout_row_dynamic(context , 30 , 1);
			animation.setTime(nk_propertyf(context , "#Default Frame Millis:" , 0 , animation.getFrameTime.getAsFloat() , 999999f , 1f , 1f));

			nk_layout_row_dynamic(context , 20 , 1);
			nk_text(context , "0 ms: frame is off during playback" , textOptions);

			nk_layout_row_dynamic(context , 10 , 1);
			nk_spacer(context);

			/*
			 * The selected frame
			 */

			if(!animation.isEmpty()) layoutSelectedFrame(editor , context , animation);

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "Click artboards to add them as frames. Click a frame's artboard to select it.");

			String rejection = Editor.theAddFrameBrush.rejection(animation);
			if(rejection != null) {

				nk_layout_row_dynamic(context , 40 , 1);
				nk_label_colored_wrap(context , rejection , NkColor.malloc(stack).set((byte) 0xff , (byte) 0x50 , (byte) 0x50 , (byte) 0xff));

			}

		}

	}

	/**
	 * Lays out the length of the current frame, and buttons to move, go to and remove it.
	 */
	private void layoutSelectedFrame(Editor editor , NkContext context , Animation animation) {

		int index = animation.currentFrameIndex() , number = animation.numberFrames();
		AnimationFrame frame = animation.getFrame(index);
		Artboard artboard = frame.board();

		nk_layout_row_dynamic(context , 20 , 1);
		nk_text(context , "Frame " + (index + 1) + ": " + editor.getArtboardUIName(artboard) , textOptions);

		//a frame either shares the animation's default length or has its own, which is only editable while it does
		boolean own = hasOwnLength(animation , frame);
		nk_layout_row_dynamic(context , 30 , 2);
		boolean wantsOwn = nk_check_label(context , "Custom Time" , own);

		if(wantsOwn != own) {

			if(wantsOwn) animation.setFrameAsNonDefault(index , frame.time());
			else frame.time(animation.defaultSwapTime());
			own = wantsOwn;

		}

		if(!own) nk_text(context , "Default: " + Math.round(frame.time()) + " ms" , textOptions);
		else frame.timeContainer().set(nk_propertyf(context , "#Millis:" , 0 , frame.time() , 999999f , 1f , 1f));

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Move Earlier") && index > 0) moveFrame(animation , index , index - 1);
		if(nk_button_text(context , "Move Later") && index < number - 1) moveFrame(animation , index , index + 1);

		nk_layout_row_dynamic(context , 30 , 2);
		if(nk_button_text(context , "Go To")) editor.moveCameraToFit(artboard);
		if(nk_button_text(context , "Remove")) editor.eventPush(new ModifyArtboardInAnimationStatusEvent(project , artboard));

	}

	/**
	 * Returns whether {@code frame} has its own length rather than sharing the animation's default.
	 */
	private boolean hasOwnLength(Animation animation , AnimationFrame frame) {

		return frame.timeContainer() != animation.defaultSwapTime();

	}

	/**
	 * Moves the frame at {@code from} to {@code to}, keeping it selected.
	 */
	private void moveFrame(Animation animation , int from , int to) {

		animation.setFramePosition(from , to);
		animation.currentFrameIndex(to);

	}

	/**
	 * Pauses {@code animation} and shows its frame at {@code index}, so the preview stays on it.
	 */
	private void selectFrame(Animation animation , int index) {

		if(animation.playing()) animation.pause();
		animation.currentFrameIndex(index);

	}

	/**
	 * Toggles on or off the animation panel.
	 */
	public void toggleShow() {

		show = !show;

		if(!show) nuklear.removeUserInterface(ui);
		else {

			//artboards may have been drawn on while the panel was closed
			thumbnailsStale = true;
			nuklear.addUserInterface(ui);
			//Needed because if this UI is not in the nuklear's list of UI elements it wont be resized when the window resizes.
			ui.computePositionsAndDimensions();
			sections.computeValues();

		}

	}

	/**
	 * Returns an array containing the top left point of the frame panel.
	 *
	 * @return Array containing the top left coordinates of the animation frame panel.
	 */
	public int[] topLeftPointOfAnimationFrameSlot() {

		return new int[] {framePanelX , framePanelY};

	}

	/**
	 * Returns the dimensions of the animation frame slot, i.e., the scissor dimensions for the slot.
	 *
	 * @return Dimensions of the scissor space.
	 */
	public int[] dimensionsOfAnimationFrameSlot() {

		return new int[] {framePanelWidth , framePanelHeight};

	}

	/**
	 * Returns whether this animation panel is showing.
	 *
	 * @return {@code true} if this animation panel is showing.
	 */
	public boolean showing() {

		return show;

	}

	/**
	 * Zooms in or out the animation panel.
	 *
	 * @param out {@code true} if the panel should zoom out
	 */
	public void zoom(boolean out) {

		//10% per scroll notch, like the main camera
		if(out) zoom *= 1.1f;
		else zoom /= 1.1f;

	}

	/**
	 * Translates the animation panel frame.
	 *
	 * @param x x translation value
	 * @param y y translation value
	 */
	public void translate(float x , float y) {

		xTranslation += x;
		yTranslation += y;

	}

	/**
	 * Draws the current frame of {@code animation} into the preview texture, which the panel shows as an image, and rebuilds the frame
	 * thumbnails if they're out of date. Call before the UI is rendered, so the images are up to date when Nuklear draws them.
	 *
	 * @param animation the current animation
	 */
	@RenderThreadOnly public void renderPreview(Animation animation) {

		renderThumbnailsIfStale(animation);

		int width = previewWidth , height = previewHeight;
		AnimationFrame frame = animation.getCurrentFrame();
		if(width <= 0 || height <= 0 || frame == null) return;

		FramePreviewTarget.fitProjection(frame.board() , width , height , zoom , xTranslation , yTranslation , previewProjection);
		preview.begin(width , height);
		animation.renderCurrentFrame(previewProjection);
		preview.end();

	}

	/**
	 * Renders every frame of {@code animation} into its thumbnail, if the thumbnails were made for another animation or another list of
	 * frames, or the panel was just opened.
	 */
	@RenderThreadOnly private void renderThumbnailsIfStale(Animation animation) {

		int number = animation.numberFrames();

		if(!thumbnailsStale && animation == thumbnailsAnimation && number == thumbnailBoards.length) {

			boolean same = true;
			for(int i = 0 ; i < number && same ; i++) same = animation.getFrame(i).board() == thumbnailBoards[i];
			if(same) return;

		}

		int[] textures = new int[number];
		Artboard[] boards = new Artboard[number];
		Matrix4f projection = new Matrix4f();

		for(int i = 0 ; i < number ; i++) {

			if(i == thumbnailTargets.size()) thumbnailTargets.add(new FramePreviewTarget());
			FramePreviewTarget target = thumbnailTargets.get(i);

			boards[i] = animation.getFrame(i).board();
			FramePreviewTarget.fitProjection(boards[i] , THUMBNAIL_SIZE , THUMBNAIL_SIZE , 1f , 0 , 0 , projection);
			target.begin(THUMBNAIL_SIZE , THUMBNAIL_SIZE);
			animation.renderFrame(i , projection);
			target.end();
			textures[i] = target.texture();

		}

		thumbnailBoards = boards;
		thumbnailsAnimation = animation;
		thumbnailsStale = false;
		thumbnails = textures;

	}

	private Animation animation() {

		if(project == null) return null;
		return project.currentAnimation();

	}

	private void togglePlay() {

		if(animation() != null && animation().numberFrames() > 0) animation().togglePlaying();

	}

	/**
	 * Returns the x position of the animation panel itself.
	 *
	 * @return X position of the animation panel.
	 */
	public int xPosition() {

		return ui.positioner.leftX();

	}

	/**
	 * Returns the width of the animation panel itself.
	 *
	 * @return Width of the animation panel.
	 */
	public int width() {

		return ui.positioner.width();

	}

	/**
	 * Returns the y position of the animation panel itself.
	 *
	 * @return Y position of the animation panel.
	 */
	public int yPosition() {

		return ui.positioner.topY();

	}

	@Override public void shutDown() {

		if(!show) toggleShow();

		//the buffers are freed once, and the panel never lays out again after this
		if(!buffersFreed) {

			buffersFreed = true;
			memFree(filterBuffer);
			memFree(filterLength);

		}

	}

	@Override public boolean isFreed() {

		return ui.isFreed();

	}

}
