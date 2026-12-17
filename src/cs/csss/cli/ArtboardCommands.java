package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;
import static org.lwjgl.opengl.GL11C.GL_MAX_TEXTURE_SIZE;
import static org.lwjgl.opengl.GL11C.glGetInteger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import cs.csss.editor.event.CreateArtboardEvent;
import cs.csss.editor.event.DeepCopyArtboardEvent;
import cs.csss.editor.event.RemoveArtboardEvent;
import cs.csss.editor.event.RenameArtboardEvent;
import cs.csss.editor.event.TransformArtboardEvent;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardTransform;
import cs.csss.project.CSSSProject;
import cs.csss.project.io.ImageImporter;

/**
 * Commands that import, make, name, remove, copy, turn and select artboards. Artboards are named by their names, which are unique.
 */
final class ArtboardCommands {

	private static final String AREA = "Artboards";

	private ArtboardCommands() {}

	static void register() {

		CliCommands.add(AREA , "-import-image" , "PATH" , "Imports a PNG, JPEG or BMP image as a new artboard, named after its file with the extension, such as hero.png, unless -name is given.")
			.option("-name" , "NAME" , "Names the artboard instead.")
			.details("Like importing in the app, this can't be undone.")
			.run(ArtboardCommands::importImage);

		CliCommands.add(AREA , "-new-artboard" , "W H" , "Makes a new artboard W pixels wide and H tall.")
			.option("-name" , "NAME" , "Names the artboard; otherwise it gets the next free number.")
			.run(ArtboardCommands::newArtboard);

		CliCommands.add(AREA , "-rename-artboard" , "NAME NEW_NAME" , "Renames an artboard.")
			.run(ArtboardCommands::rename);

		CliCommands.add(AREA , "-remove-artboard" , "NAME" , "Removes an artboard.")
			.run((context , invocation) -> {

				Artboard artboard = context.artboard(invocation.value(0));
				context.push(new RemoveArtboardEvent(context.project() , artboard));
				return "removed " + quote(artboard.name);

			});

		CliCommands.add(AREA , "-copy-artboard" , "NAME" , "Copies an artboard, with its layers, as a new artboard.")
			.option("-name" , "NAME" , "Names the copy; otherwise it gets the next free number.")
			.run(ArtboardCommands::copy);

		CliCommands.add(AREA , "-transform-artboard" , "NAME HOW" , "Reflects or rotates an artboard.")
			.details(
				"HOW is reflect-x, reflect-y, rotate-90, rotate-180 or rotate-270; rotations are counterclockwise, and quarter turns need a " +
				"square artboard. Artboards with placed tiles can't be transformed."
			)
			.run(ArtboardCommands::transform);

		CliCommands.add(AREA , "-select-artboard" , "NAME" , "Makes an artboard the current one, which artboard scripts run on by default.")
			.run((context , invocation) -> {

				Artboard artboard = context.artboard(invocation.value(0));
				context.editor().selectArtboard(artboard);
				return "current artboard is " + quote(artboard.name);

			});

	}

	private static String importImage(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Path path = context.path(invocation.value(0));
		if(!Files.isRegularFile(path)) throw new CliException(path + " doesn't exist.");

		String fileName = path.getFileName().toString();
		String lowerCase = fileName.toLowerCase(Locale.ROOT);
		String extension =
			lowerCase.endsWith(".png") ? ".png" :
			lowerCase.endsWith(".bmp") ? ".bmp" :
			lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg") ? ".jpg" :
			null;

		if(extension == null) throw new CliException(fileName + " isn't a PNG, JPEG or BMP image.");

		//named after the file, as images dropped on the app are
		String name = invocation.option("-name" , fileName);
		if(name.isBlank()) throw new CliUsageException("an artboard's name can't be blank.");

		//the image readers only take these extensions in lower case, so a file named otherwise, such as Hero.PNG, is read from a copy
		Path copied = null;
		try {

			Path readFrom = path;
			if(!fileName.endsWith(extension)) {

				copied = Files.createTempFile("Sprite Studio import " , extension);
				Files.copy(path , copied , StandardCopyOption.REPLACE_EXISTING);
				readFrom = copied;

			}

			String imported = importImage(context , project , readFrom , fileName , name);
			//other commands need the name exactly, and a file's name keeps its extension, which callers don't expect
			return invocation.has("-name") ? imported : imported + "; other commands name it " + quote(name) + ", extension included, or give -name to choose a name";

		} catch(IOException e) {

			throw new CliException(fileName + " couldn't be read: " + e.getMessage() , e);

		} finally {

			if(copied != null) try {

				Files.deleteIfExists(copied);

			} catch(IOException e) {}

		}

	}

	private static String importImage(CliContext context , CSSSProject project , Path readFrom , String fileName , String name) {

		ImageImporter importer;
		try {

			importer = new ImageImporter(readFrom.toString() , project.channelsPerPixel());

		} catch(RuntimeException e) {

			//the image readers fail without a message when the file isn't the image its extension says
			String reason = e.getMessage() != null ? e.getMessage() : "it isn't a valid image of its kind, or is damaged.";
			throw new CliException(fileName + " couldn't be read: " + reason , e);

		}

		Artboard artboard;
		try {

			artboard = context.render(() -> {

				Artboard made = project.createArtboard(name , importer.width() , importer.height() , false);
				importer.copyToArtboard(made);
				return made;

			});

		} finally {

			importer.shutDown();

		}

		//artboard scripts run on the current artboard, so the first one made becomes it, as a new artboard does
		if(project.currentArtboard() == null) project.currentArtboard(artboard);
		return "imported " + quote(artboard.name) + " (" + artboard.width() + " x " + artboard.height() + ")";

	}

	private static String newArtboard(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		int maximum = context.render(() -> glGetInteger(GL_MAX_TEXTURE_SIZE));
		int width = invocation.integer(0 , "W" , 1 , maximum);
		int height = invocation.integer(1 , "H" , 1 , maximum);
		String name = invocation.option("-name");
		if(name != null && name.isBlank()) throw new CliUsageException("an artboard's name can't be blank.");

		CreateArtboardEvent event = new CreateArtboardEvent(project , width , height);
		context.push(event);
		Artboard artboard = event.artboard();
		//renamed in the same step, so undoing removes it and redoing brings it back with this name
		if(name != null) project.renameArtboard(artboard , name);
		return "made " + quote(artboard.name) + " (" + width + " x " + height + ")";

	}

	private static String rename(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Artboard artboard = context.artboard(invocation.value(0));
		String previous = artboard.name , name = invocation.value(1);
		if(name.equals(previous)) return quote(previous) + " already has that name";
		if(name.isBlank()) throw new CliUsageException("an artboard's name can't be blank.");
		//names must be unique, because saved files refer to artboards by name
		if(!project.canRenameArtboard(artboard , name)) throw new CliException("another artboard is already named " + quote(name) + ".");

		context.push(new RenameArtboardEvent(project , artboard , name));
		return "renamed " + quote(previous) + " to " + quote(artboard.name);

	}

	private static String copy(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Artboard source = context.artboard(invocation.value(0));
		String name = invocation.option("-name");
		if(name != null && name.isBlank()) throw new CliUsageException("an artboard's name can't be blank.");

		DeepCopyArtboardEvent event = new DeepCopyArtboardEvent(project , source);
		context.push(event);
		Artboard copy = event.copy();
		if(name != null) project.renameArtboard(copy , name);
		return "copied " + quote(source.name) + " as " + quote(copy.name);

	}

	private static String transform(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Artboard artboard = context.artboard(invocation.value(0));
		ArtboardTransform transform = switch(invocation.value(1).toLowerCase(Locale.ROOT)) {

			case "reflect-x" -> ArtboardTransform.REFLECT_X;
			case "reflect-y" -> ArtboardTransform.REFLECT_Y;
			case "rotate-90" -> ArtboardTransform.ROTATE_90;
			case "rotate-180" -> ArtboardTransform.ROTATE_180;
			case "rotate-270" -> ArtboardTransform.ROTATE_270;
			default -> throw new CliUsageException(
				"HOW must be reflect-x, reflect-y, rotate-90, rotate-180 or rotate-270, not \"" + invocation.value(1) + "\"."
			);

		};

		//placed tiles show their tile as it is, so they can't be turned with the rest of the artboard, as in the app
		if(artboard.hasPlacedTiles()) throw new CliException(quote(artboard.name) + " has a level or placed tiles, so it can't be transformed.");
		if(transform.swapsAxes() && artboard.width() != artboard.height()) {

			throw new CliException(String.format(
				"%s is %d x %d; only square artboards can be turned a quarter." ,
				quote(artboard.name) ,
				artboard.width() ,
				artboard.height()
			));

		}

		context.push(new TransformArtboardEvent(project , artboard , transform));
		return quote(artboard.name) + " " + invocation.value(1).toLowerCase(Locale.ROOT);

	}

}
