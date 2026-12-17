package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.io.CTSP2File;
import cs.csss.project.io.CTSP3File;
import cs.csss.project.io.CTSPFile;

/**
 * Commands that make, load and save projects. Unlike the app, which keeps projects in {@code data/projects}, they take any path.
 */
final class ProjectCommands {

	private static final String AREA = "Projects";

	private ProjectCommands() {}

	static void register() {

		CliCommands.add(AREA , "-new-project" , "NAME" , "Makes a new project and closes the open one without saving it.")
			.option("-channels" , "N" , "Channels per pixel: 1 gray, 2 gray and alpha, 3 RGB, 4 RGBA (the default).")
			.option("-palette" , "W H" , "Size of the palette in cells, at most 256 x 256 (the default).")
			.noProject()
			.run(ProjectCommands::newProject);

		CliCommands.add(AREA , "-load" , "PATH" , "Loads a project file (.ctsp3, .ctsp2 or .ctsp) and closes the open one without saving it.")
			.noProject()
			.run(ProjectCommands::load);

		CliCommands.add(AREA , "-save" , "[PATH]" , "Saves the project as a .ctsp3 file, by default where it was loaded from or last saved.")
			.details("A project loaded from an older .ctsp2 or .ctsp file is saved beside it as .ctsp3. The file is replaced only once it is written.")
			.run(ProjectCommands::save);

	}

	private static String newProject(CliContext context , Invocation invocation) {

		String name = invocation.value(0);
		if(name.isBlank()) throw new CliUsageException("a project's name can't be blank.");

		int channels = invocation.optionInteger("-channels" , 1 , 4 , 4);
		int paletteWidth = ArtboardPalette.MAX_WIDTH , paletteHeight = ArtboardPalette.MAX_HEIGHT;
		if(invocation.has("-palette")) {

			paletteWidth = Switches.integer(invocation.optionValues("-palette").get(0) , "-palette's width" , 1 , ArtboardPalette.MAX_WIDTH);
			paletteHeight = Switches.integer(invocation.optionValues("-palette").get(1) , "-palette's height" , 1 , ArtboardPalette.MAX_HEIGHT);

		}

		Engine engine = context.engine();
		int width = paletteWidth , height = paletteHeight;
		CSSSProject project = context.render(() -> {

			CSSSProject made = new CSSSProject(engine , name , channels , width , height);
			made.initialize();
			return made;

		});

		//shuts down the previous project and clears its events
		engine.currentProject(project);
		context.projectFile(null);
		return "made " + quote(name) + " with " + channels + " channels and a " + width + " x " + height + " palette";

	}

	private static String load(CliContext context , Invocation invocation) {

		Path path = context.path(invocation.value(0));
		if(!Files.isRegularFile(path)) throw new CliException(path + " doesn't exist.");

		String fileName = path.getFileName().toString();
		String extension = extension(fileName);
		String stem = fileName.substring(0 , fileName.length() - extension.length());
		Engine engine = context.engine();

		CSSSProject loaded = switch(extension) {

			case CTSP3File.FILE_EXTENSION -> {

				CTSP3File file = new CTSP3File(stem);
				read(path , file);
				yield context.render(() -> new CSSSProject(engine , file));

			}

			case CTSP2File.FILE_EXTENSION -> {

				CTSP2File file = new CTSP2File(stem);
				read(path , file);
				yield context.render(() -> new CSSSProject(engine , file));

			}

			case CTSPFile.DEFAULT_FILE_EXTENSION -> {

				CTSPFile file = new CTSPFile(stem);
				read(path , file);
				yield context.render(() -> new CSSSProject(engine , file));

			}

			default -> throw new CliException(fileName + " isn't a project file; projects are .ctsp3, .ctsp2 or .ctsp files.");

		};

		//shuts down the previous project and clears its events
		engine.currentProject(loaded);
		if(loaded.loadProblem() != null) context.warn(loaded.loadProblem());

		//projects are saved as CTSP3, so an older file is saved beside itself rather than over itself
		Path saveTo = extension.equals(CTSP3File.FILE_EXTENSION) ? path : path.resolveSibling(stem + CTSP3File.FILE_EXTENSION);
		context.projectFile(saveTo);

		int artboards = loaded.getNumberNonCopiedArtboards() , animations = loaded.numberAnimations();
		return "loaded " + quote(loaded.name()) + ": " + artboards + (artboards == 1 ? " artboard, " : " artboards, ") + animations + (animations == 1 ? " animation" : " animations");

	}

	private static void read(Path path , CTSPFile file) {

		try(FileInputStream reader = new FileInputStream(path.toFile())) {

			file.read(reader);

		} catch(IOException | RuntimeException e) {

			throw new CliException(path + " couldn't be read: " + e.getMessage() , e);

		}

	}

	private static String save(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Path path = invocation.numberValues() > 0 ? context.path(invocation.value(0)) : context.projectFile();
		if(path == null) throw new CliException("this project hasn't been loaded or saved yet, so -save needs a PATH.");

		String fileName = path.getFileName().toString();
		String extension = extension(fileName);
		if(extension.isEmpty()) {

			fileName += CTSP3File.FILE_EXTENSION;
			path = path.resolveSibling(fileName);

		} else if(!extension.equals(CTSP3File.FILE_EXTENSION)) throw new CliException("projects are saved as " + CTSP3File.FILE_EXTENSION + " files.");

		Path folder = path.getParent();
		if(folder != null && !Files.isDirectory(folder)) throw new CliException("the folder " + folder + " doesn't exist.");

		//the saved project is named after its file, as the app's Save As does
		String name = fileName.substring(0 , fileName.length() - CTSP3File.FILE_EXTENSION.length());
		//written beside the file first, so a failed save leaves the old file as it was
		Path written = path.resolveSibling(fileName + ".saving");

		//shapes and lines are in their layers' pixels, which are saved without them
		context.render(() -> project.forEachNonShallowCopiedArtboard(Artboard::withdrawAllObjects));
		try {

			try(FileOutputStream writer = new FileOutputStream(written.toFile())) {

				new CTSP3File(project , name).write(writer);
				writer.flush();

			}

			replace(written , path);

		} catch(IOException | RuntimeException e) {

			try {

				Files.deleteIfExists(written);

			} catch(IOException f) {}

			throw new CliException(path + " couldn't be saved: " + e.getMessage() , e);

		} finally {

			context.render(() -> project.forEachNonShallowCopiedArtboard(Artboard::showAllObjects));

		}

		context.projectFile(path);
		return "saved " + path;

	}

	private static void replace(Path written , Path path) throws IOException {

		try {

			Files.move(written , path , StandardCopyOption.REPLACE_EXISTING , StandardCopyOption.ATOMIC_MOVE);

		} catch(AtomicMoveNotSupportedException e) {

			Files.move(written , path , StandardCopyOption.REPLACE_EXISTING);

		}

	}

	/*
	 * The extension of a file name in lower case, with its dot, or "" if it has none.
	 */
	private static String extension(String fileName) {

		int dot = fileName.lastIndexOf('.');
		return dot <= 0 ? "" : fileName.substring(dot).toLowerCase(Locale.ROOT);

	}

}
