package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import cs.csss.editor.event.CreateAnimationEvent;
import cs.csss.editor.event.ModifyArtboardInAnimationStatusEvent;
import cs.csss.editor.event.RenameAnimationEvent;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;

/**
 * Commands that make, name and delete animations, add, remove and reorder their frames, and set how long frames show. Animations are named
 * by their names, frames by their index from 0.
 */
final class AnimationCommands {

	private static final String AREA = "Animations";

	private AnimationCommands() {}

	static void register() {

		CliCommands.add(AREA , "-new-animation" , "NAME" , "Makes a new, empty animation.")
			.run(AnimationCommands::newAnimation);

		CliCommands.add(AREA , "-rename-animation" , "NAME NEW_NAME" , "Renames an animation.")
			.run(AnimationCommands::rename);

		CliCommands.add(AREA , "-delete-animation" , "NAME" , "Deletes an animation; its frames' artboards become loose again.")
			.details("Like deleting an animation in the app, this can't be undone.")
			.run((context , invocation) -> {

				CSSSProject project = context.project();
				Animation animation = animation(context , invocation.value(0));
				context.render(() -> project.removeAnimation(animation));
				return "deleted " + quote(animation.name());

			});

		CliCommands.add(AREA , "-add-frames" , "ANIMATION" , "Adds artboards to the end of an animation, in the order given.")
			.repeatable("-artboard" , "NAME" , "An artboard to add as a frame; one in another animation is shared, not copied.")
			.details("Each frame added is its own undo step.")
			.run(AnimationCommands::addFrames);

		CliCommands.add(AREA , "-remove-frame" , "ANIMATION INDEX" , "Removes a frame from an animation; its artboard becomes loose again.")
			.run(AnimationCommands::removeFrame);

		CliCommands.add(AREA , "-move-frame" , "ANIMATION FROM TO" , "Moves a frame from one index to another.")
			.details("The artboards are arranged again so they are in frame order. This can't be undone, as in the app.")
			.run(AnimationCommands::moveFrame);

		CliCommands.add(AREA , "-frame-time" , "ANIMATION MS" , "Sets how many milliseconds an animation's frames show, by default.")
			.option("-frame" , "INDEX" , "Sets it for this frame alone instead.")
			.details("Frames without a time of their own show for the default. This can't be undone, as in the app.")
			.run(AnimationCommands::frameTime);

	}

	private static String newAnimation(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		String name = invocation.value(0);
		if(name.isBlank()) throw new CliUsageException("an animation's name can't be blank.");
		for(Iterator<Animation> x = project.animations() ; x.hasNext() ; ) if(x.next().name().equals(name)) {

			throw new CliException("an animation is already named " + quote(name) + ".");

		}

		context.push(new CreateAnimationEvent(project , name));
		return "made " + quote(name);

	}

	private static String rename(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Animation animation = animation(context , invocation.value(0));
		String previous = animation.name() , name = invocation.value(1);
		if(name.equals(previous)) return quote(previous) + " already has that name";
		if(name.isBlank()) throw new CliUsageException("an animation's name can't be blank.");
		if(!project.canRenameAnimation(animation , name)) throw new CliException("another animation is already named " + quote(name) + ".");

		context.push(new RenameAnimationEvent(project , animation , name));
		return "renamed " + quote(previous) + " to " + quote(name);

	}

	private static String addFrames(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Animation animation = animation(context , invocation.value(0));
		List<String> names = invocation.each("-artboard");
		if(names.isEmpty()) throw new CliUsageException("name the artboards to add with -artboard.");

		//every artboard is checked before any is added, so a bad name adds nothing. The event toggles, so an artboard already in the
		//animation, or given twice, would be removed again
		List<Artboard> artboards = new ArrayList<>();
		for(String name : names) {

			Artboard artboard = context.artboard(name);
			if(animation.hasArtboard(artboard)) throw new CliException(quote(artboard.name) + " is already a frame of " + quote(animation.name()) + ".");
			if(artboards.contains(artboard)) throw new CliUsageException(quote(artboard.name) + " is given twice.");
			artboards.add(artboard);

		}

		//the event adds to the current animation
		project.currentAnimation(animation);
		for(Artboard x : artboards) context.push(new ModifyArtboardInAnimationStatusEvent(project , x));

		return "added " + names.size() + " frame" + (names.size() == 1 ? "" : "s") + " to " + quote(animation.name()) + ", which has " + animation.numberFrames();

	}

	private static String removeFrame(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Animation animation = animation(context , invocation.value(0));
		int index = frameIndex(animation , invocation.value(1) , "INDEX");

		project.currentAnimation(animation);
		//the event removes the artboard of the frame, which may be a shallow copy, since it toggles
		context.push(new ModifyArtboardInAnimationStatusEvent(project , animation.getFrame(index).board()));
		return "removed frame " + index + " of " + quote(animation.name());

	}

	private static String moveFrame(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Animation animation = animation(context , invocation.value(0));
		int from = frameIndex(animation , invocation.value(1) , "FROM") , to = frameIndex(animation , invocation.value(2) , "TO");
		if(from == to) return "frame " + from + " is already there";

		context.render(() -> {

			animation.setFramePosition(from , to);
			project.arrangeArtboards();

		});

		return "moved frame " + from + " of " + quote(animation.name()) + " to " + to;

	}

	private static String frameTime(CliContext context , Invocation invocation) {

		Animation animation = animation(context , invocation.value(0));
		float milliseconds;
		try {

			milliseconds = Float.parseFloat(invocation.value(1));

		} catch(NumberFormatException e) {

			throw new CliUsageException("MS must be a number of milliseconds, not \"" + invocation.value(1) + "\".");

		}

		if(!(milliseconds >= 0) || Float.isInfinite(milliseconds)) throw new CliUsageException("MS must be 0 or more, not " + invocation.value(1) + ".");

		if(invocation.has("-frame")) {

			int index = frameIndex(animation , invocation.option("-frame") , "-frame");
			animation.setFrameTime(index , milliseconds);
			return "frame " + index + " of " + quote(animation.name()) + " shows for " + SessionCommands.milliseconds(milliseconds) + " ms";

		}

		animation.setTime(milliseconds);
		return quote(animation.name()) + "'s frames show for " + SessionCommands.milliseconds(milliseconds) + " ms by default";

	}

	/**
	 * Returns the animation named {@code name}.
	 *
	 * @param context the session
	 * @param name an animation's name
	 * @return The animation.
	 * @throws CliException if no animation has that name.
	 */
	static Animation animation(CliContext context , String name) {

		for(Iterator<Animation> x = context.project().animations() ; x.hasNext() ; ) {

			Animation animation = x.next();
			if(animation.name().equals(name)) return animation;

		}

		List<String> names = new ArrayList<>();
		for(Iterator<Animation> x = context.project().animations() ; x.hasNext() ; ) names.add(x.next().name());
		throw CliContext.notFound("no animation is named " + quote(name) , name , names);

	}

	private static int frameIndex(Animation animation , String text , String what) {

		if(animation.numberFrames() == 0) throw new CliException(quote(animation.name()) + " has no frames.");
		return Switches.integer(text , what , 0 , animation.numberFrames() - 1);

	}

}
