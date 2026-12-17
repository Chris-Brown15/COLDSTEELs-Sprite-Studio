package cs.csss.editor.event;

import java.util.Iterator;
import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Animation;
import cs.csss.project.CSSSProject;

/**
 * Event for creating an animation. Undoing removes the animation from the project. Only produced from
 * {@link cs.csss.engine.Engine#startNewAnimation() Engine.startNewAnimation()}.
 */
@RenderThreadOnly public class CreateAnimationEvent extends CSSSEvent {

	private final CSSSProject project;
	private final String name;
	private Animation animation , previousCurrent;

	/**
	 * Creates a new animation event.
	 *
	 * @param project project to own the newly created animation
	 * @param name name of the animation
	 */
	public CreateAnimationEvent(CSSSProject project , String name) {

		super(true , false);
		this.project = Objects.requireNonNull(project);
		this.name = Objects.requireNonNull(name);

	}

	@Override public void _do() {

		previousCurrent = project.currentAnimation();

		//made once, so redoing brings back the same animation
		if(animation == null) animation = project.createAnimation(name);
		else project.addAnimation(animation);

	}

	@Override public void undo() {

		boolean wasCurrent = project.currentAnimation() == animation;
		project.removeAnimation(animation);

		if(wasCurrent && previousCurrent != null) {

			//the previous animation may have been deleted outside of the undo stack
			Iterator<Animation> animations = project.animations();
			while(animations.hasNext()) if(animations.next() == previousCurrent) {

				project.currentAnimation(previousCurrent);
				break;

			}

		}

	}

}
