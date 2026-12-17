package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardLayout;
import cs.csss.project.CSSSProject;

/**
 * Commands for how artboards and animations are laid out, which is where they land in an exported image. The layout settings start as the
 * user saved them in the app; {@code -layout} changes them for this run only, and the settings file is never written.
 */
final class LayoutCommands {

	private static final String AREA = "Layout";

	//the limit of the app's Layout menu
	private static final int MAX_GAP = 999;

	private LayoutCommands() {}

	static void register() {

		CliCommands.add(AREA , "-layout" , "" , "Changes the layout settings for this run, then arranges the artboards; prints the settings.")
			.option("-gap" , "N" , "Pixels between animations in a row, 0 to 999.")
			.option("-loose-gap" , "N" , "Pixels between loose artboards, 0 to 999.")
			.option("-row-gap" , "N" , "Pixels between rows, 0 to 999.")
			.option("-mix" , "ON|OFF" , "Whether loose artboards fill space left in animation rows.")
			.option("-wide-below" , "ON|OFF" , "Whether a loose artboard wider than every animation goes below them rather than on top.")
			.details("The settings start as saved in the app's Layout menu, and the app's settings aren't changed.")
			.noProject()
			.run(LayoutCommands::layout);

		CliCommands.add(AREA , "-append-to-top-row" , "ON|OFF" , "Puts a loose artboard or an animation after the top row, or back.")
			.option("-artboard" , "NAME" , "The loose artboard to move.")
			.option("-animation" , "NAME" , "The animation to move.")
			.run(LayoutCommands::appendToTopRow);

		CliCommands.add(AREA , "-move-artboard" , "NAME X Y" , "Moves a loose artboard's bottom left to world position X Y, where y grows upward.")
			.details("Like the export dialogue's Freemove, positions last until the artboards are next arranged, so move them right before -export.")
			.run(LayoutCommands::moveArtboard);

		CliCommands.add(AREA , "-move-animation" , "NAME X Y" , "Moves an animation's first frame's bottom left to world position X Y; the rest follow.")
			.details("Like the export dialogue's Freemove, positions last until the artboards are next arranged, so move them right before -export.")
			.run(LayoutCommands::moveAnimation);

		CliCommands.add(AREA , "-arrange" , "" , "Arranges the artboards and animations by the layout settings again.")
			.run((context , _) -> {

				CSSSProject project = context.project();
				context.render(project::arrangeArtboards);
				return null;

			});

	}

	private static String layout(CliContext context , Invocation invocation) {

		ArtboardLayout.Settings old = ArtboardLayout.settings();
		ArtboardLayout.Settings changed = new ArtboardLayout.Settings(
			invocation.optionInteger("-gap" , 0 , MAX_GAP , old.horizontalGap()) ,
			invocation.optionInteger("-loose-gap" , 0 , MAX_GAP , old.looseHorizontalGap()) ,
			invocation.optionInteger("-row-gap" , 0 , MAX_GAP , old.verticalGap()) ,
			invocation.has("-mix") ? Switches.onOff(invocation.option("-mix") , "-mix") : old.mixLoose() ,
			invocation.has("-wide-below") ? Switches.onOff(invocation.option("-wide-below") , "-wide-below") : old.bigArtboardBelow()
		);

		ArtboardLayout.settings(changed);
		if(context.hasProject()) {

			CSSSProject project = context.project();
			context.render(project::arrangeArtboards);

		}

		return String.format(
			"gap %d, loose gap %d, row gap %d, mix %s, wide below %s" ,
			changed.horizontalGap() ,
			changed.looseHorizontalGap() ,
			changed.verticalGap() ,
			changed.mixLoose() ? "on" : "off" ,
			changed.bigArtboardBelow() ? "on" : "off"
		);

	}

	private static String appendToTopRow(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		boolean on = Switches.onOff(invocation.value(0) , "ON|OFF");
		String artboardName = invocation.option("-artboard") , animationName = invocation.option("-animation");
		if((artboardName == null) == (animationName == null)) throw new CliUsageException("give -artboard NAME or -animation NAME.");

		String moved;
		if(artboardName != null) {

			Artboard artboard = context.artboard(artboardName);
			//as in the app's inspector, only loose artboards can be appended; the others are placed with their animation
			if(!project.isLoose(artboard)) throw new CliException(quote(artboard.name) + " is in an animation; append the animation instead.");
			project.setAppendedToTopRow(artboard , on);
			moved = quote(artboard.name);

		} else {

			Animation animation = AnimationCommands.animation(context , animationName);
			project.setAppendedToTopRow(animation , on);
			moved = quote(animation.name());

		}

		context.render(project::arrangeArtboards);
		return moved + (on ? " follows the top row" : " is placed as usual");

	}

	private static String moveArtboard(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Artboard artboard = context.artboard(invocation.value(0));
		if(!project.isLoose(artboard)) throw new CliException(quote(artboard.name) + " is in an animation; move the animation instead.");

		int x = invocation.integer(1 , "X" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		int y = invocation.integer(2 , "Y" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		int deltaX = x - (int) artboard.leftX() , deltaY = y - (int) artboard.bottomY();
		context.render(() -> artboard.translate(deltaX , deltaY));
		return "moved " + quote(artboard.name) + " to " + x + " " + y;

	}

	private static String moveAnimation(CliContext context , Invocation invocation) {

		Animation animation = AnimationCommands.animation(context , invocation.value(0));
		if(animation.numberFrames() == 0) throw new CliException(quote(animation.name()) + " has no frames to move.");

		int x = invocation.integer(1 , "X" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		int y = invocation.integer(2 , "Y" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		Artboard first = animation.getFrame(0).board();
		int deltaX = x - (int) first.leftX() , deltaY = y - (int) first.bottomY();
		context.render(() -> animation.forAllArtboards(artboard -> artboard.translate(deltaX , deltaY)));
		return "moved " + quote(animation.name()) + " to " + x + " " + y;

	}

}
