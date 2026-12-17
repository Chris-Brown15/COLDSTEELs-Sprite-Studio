package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.Animation;
import cs.csss.project.CSSSProject;

/**
 * Event for renaming an animation. Undoing restores the previous name.
 */
public class RenameAnimationEvent extends CSSSEvent {

	private final CSSSProject project;
	private final Animation animation;
	private final String previousName;
	private final String newName;

	/**
	 * Creates a new rename animation event.
	 *
	 * @param project the project
	 * @param animation the animation to rename
	 * @param newName the new name; the menu that produces this event makes sure no other animation uses it
	 *
	 * @throws NullPointerException if any parameter is <code>null</code>.
	 */
	public RenameAnimationEvent(CSSSProject project , Animation animation , String newName) {

		super(false , false);
		this.project = Objects.requireNonNull(project);
		this.animation = Objects.requireNonNull(animation);
		this.newName = Objects.requireNonNull(newName);
		this.previousName = animation.name();

	}

	@Override public void _do() {

		project.renameAnimation(animation , newName);

	}

	@Override public void undo() {

		project.renameAnimation(animation , previousName);

	}

}
