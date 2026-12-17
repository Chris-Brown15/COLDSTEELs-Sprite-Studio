package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.utils.FloatReference;

/**
 * Event that adds an artboard to an animation if it is not present, or removes it if it is, as well as causing all artboards to updates
 * accordingly. Undoing puts the animation back how it was, so adding the wrong artboard to an animation can be undone.
 */
@RenderThreadOnly public class ModifyArtboardInAnimationStatusEvent extends CSSSEvent {

	private final CSSSProject project;
	//the animation that was current when the event was made, since the current animation can change before this is undone or redone
	private final Animation animation;
	private final Artboard artboard;

	private final boolean initiallyAddArtboard;

	//the artboard in the frame this event is concerned with. Restoring a deleted shallow copy makes a new one, so this is kept up to date
	private Artboard frameBoard;
	//what to append to put a removed frame back, and where the frame was and its time. Unused when adding
	private Artboard restoreFrom;
	private int frameIndex = -1;
	private FloatReference timeContainer;

	/**
	 * Creates a modify artboard in animation status event.
	 *
	 * @param project the current project
	 * @param source an artboard whose status is to change
	 * @throws NullPointerException if any parameter is <code>null</code>, or the project has no current animation.
	 */
	public ModifyArtboardInAnimationStatusEvent(CSSSProject project , Artboard source) {

		super(true , false);

		this.project = Objects.requireNonNull(project);
		this.artboard = Objects.requireNonNull(source);
		this.animation = Objects.requireNonNull(project.currentAnimation());

		initiallyAddArtboard = !animation.hasArtboard(source);

		if(initiallyAddArtboard) assert !project.isCopy(source) : "This given artboard must not be a shallow copy";
		else {

			frameBoard = source;
			//decided now since a removed shallow copy is forgotten by the project
			restoreFrom = project.isCopy(source) ? project.getSource(source) : source;
			frameIndex = animation.indexOf(source);
			timeContainer = animation.getFrame(frameIndex).timeContainer();

		}

	}

	@Override public void _do() {

		if(initiallyAddArtboard) frameBoard = project.appendArtboardToAnimation(animation , artboard).board();
		else project.removeFrameFromAnimation(animation , animation.indexOf(frameBoard));

	}

	@Override public void undo() {

		if(initiallyAddArtboard) project.removeFrameFromAnimation(animation , animation.indexOf(frameBoard));
		else {

			//a shallow copy was deleted when it was removed, so it is made again from its source
			frameBoard = project.appendArtboardToAnimation(animation , restoreFrom).board();

			animation.setFramePosition(animation.numberFrames() - 1 , frameIndex);
			//a frame with its own time gets it back
			if(timeContainer != animation.defaultSwapTime()) animation.setFrameTime(frameIndex , timeContainer);

		}

	}

}
