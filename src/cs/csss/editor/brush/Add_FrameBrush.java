package cs.csss.editor.brush;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.ModifyArtboardInAnimationStatusEvent;
import cs.csss.editor.event.NOPEvent;
import cs.csss.engine.Control;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Brush used while the animation panel is open. Clicking an artboard adds it to the current animation if it can be added, or selects its
 * frame if it is already part of the animation. The artboard under the cursor is outlined to show which of these a click would do.
 */
public class Add_FrameBrush extends CSSSBrush {

	//RGBA
	private static final int
		VALID_OUTLINE = 0x3cff6eff ,
		VALID_FILL = 0x3cff6e28 ,
		IN_ANIMATION_OUTLINE = 0x9a9a9aff ,
		IN_ANIMATION_FILL = 0x9a9a9a18 ,
		INVALID_OUTLINE = 0xff3030ff ,
		INVALID_FILL = 0xff303028;

	//on screen thickness of outlines, in screen pixels
	private static final float OUTLINE_THICKNESS = 2f;

	//why the last click did nothing, and the animation it was for, so a message isn't shown for another animation
	private volatile String rejection = null;
	private volatile Animation rejectionAnimation = null;

	/**
	 * Creates an add frame brush.
	 */
	public Add_FrameBrush() {

		super("Click an artboard to add it to the current animation, or click one already in it to select its frame." , false);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		CSSSProject project = editor.project();
		Animation animation = project.currentAnimation();
		Artboard source = sourceOf(project , artboard);

		int frameIndex = project.indexOfFrameShowing(animation , source);
		if(frameIndex != -1) {

			if(animation.playing()) animation.pause();
			animation.currentFrameIndex(frameIndex);
			clearRejection();
			return new NOPEvent();

		}

		if(project.isValidArtboardForAnimation(animation , source)) {

			clearRejection();
			return new ModifyArtboardInAnimationStatusEvent(project , source);

		}

		if(!animation.isEmpty() && (source.width() != animation.frameWidth() || source.height() != animation.frameHeight())) rejection = String.format(
			"Artboard %s is %dx%d but this animation's frames are %dx%d." ,
			source.name ,
			source.width() ,
			source.height() ,
			animation.frameWidth() ,
			animation.frameHeight()
		);
		else rejection = "Artboard " + source.name + " can't be added to this animation.";

		rejectionAnimation = animation;
		return new NOPEvent();

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		CSSSProject project = editor.project();
		return
			Control.ARTBOARD_INTERACT.struck() &&
			editor.cursorInBoundsForBrush() &&
			project != null &&
			project.currentAnimation() != null &&
			artboard != null;

	}

	/**
	 * Returns why the last click with this brush did nothing, if it was for {@code animation}.
	 *
	 * @param animation the current animation
	 * @return Message explaining why an artboard couldn't be added to {@code animation}, or {@code null}.
	 */
	public String rejection(Animation animation) {

		return rejectionAnimation == animation ? rejection : null;

	}

	/**
	 * Clears the message explaining why the last click did nothing.
	 */
	public void clearRejection() {

		rejection = null;
		rejectionAnimation = null;

	}

	/**
	 * Outlines the artboard under the cursor: green if a click would add it to the current animation, gray if it is already a frame of it, and
	 * red if it can't be added.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 * @param editor the editor
	 */
	@RenderThreadOnly public void render(SCNanoVGFrame frame , Editor editor) {

		CSSSProject project = editor.project();
		if(project == null || !editor.cursorInBoundsForBrush()) return;

		Animation animation = project.currentAnimation();
		if(animation == null) return;

		float[] cursor = editor.cursorCoords();
		Artboard hovered = project.artboardAt(cursor[0] , cursor[1]);
		if(hovered == null) return;

		int outline , fill;
		if(project.indexOfFrameShowing(animation , sourceOf(project , hovered)) != -1) {

			outline = IN_ANIMATION_OUTLINE;
			fill = IN_ANIMATION_FILL;

		} else if(project.isValidArtboardForAnimation(animation , sourceOf(project , hovered))) {

			outline = VALID_OUTLINE;
			fill = VALID_FILL;

		} else {

			outline = INVALID_OUTLINE;
			fill = INVALID_FILL;

		}

		//stroke widths are given to NanoVG in screen pixels as is, so the thickness needs no zoom conversion
		frame.newPath()
			.fillColor(fill)
			.strokeColor(outline)
			.strokeWidth(OUTLINE_THICKNESS)
			.moveTo(hovered.leftX() , hovered.bottomY())
			.lineTo(hovered.rightX() , hovered.bottomY())
			.lineTo(hovered.rightX() , hovered.topY())
			.lineTo(hovered.leftX() , hovered.topY())
			.lineTo(hovered.leftX() , hovered.bottomY())
			.fill()
			.stroke()
			.closePath();

	}

	/**
	 * Clicking an alias means its source, since aliases can't themselves be added to animations.
	 */
	private static Artboard sourceOf(CSSSProject project , Artboard artboard) {

		return project.isCopy(artboard) ? project.getSource(artboard) : artboard;

	}

}
