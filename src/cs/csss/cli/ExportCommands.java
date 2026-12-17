package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.ExecutionException;

import cs.csss.editor.ScriptType;
import cs.csss.engine.Engine;
import cs.csss.project.Animation;
import cs.csss.project.CSSSProject;
import cs.csss.project.PaletteSet;
import cs.csss.project.io.ExportCallback;
import cs.csss.project.io.ExportCallbackAndName;
import cs.csss.project.io.ExportFileTypes;
import cs.csss.project.io.ExportParameters;
import cs.csss.project.io.ProjectExporter;

/**
 * Exports the project as the app's Export dialogue does: one image of every artboard and text note, and, if asked, the palettes, the
 * animations as {@code .ctsa} files and the nonvisual data as an {@code .nvq} document.
 */
final class ExportCommands {

	private static final String AREA = "Exporting";

	private ExportCommands() {}

	static void register() {

		CliCommands.add(AREA , "-export" , "" , "Exports the project as an image, and the palettes, animations and nonvisual data if asked.")
			.option("-folder" , "FOLDER" , "The folder to write to; it is made if missing. Required.")
			.option("-name" , "NAME" , "The name of the image and the .nvq file, without an extension. Required.")
			.option("-png" , "" , "Writes NAME.png.")
			.option("-bmp" , "" , "Writes NAME.bmp.")
			.option("-tga" , "" , "Writes NAME.tga.")
			.option("-jpg" , "" , "Writes NAME.jpg.")
			.option("-jpg-quality" , "N" , "JPEG quality from 1 to 100; 100 by default.")
			.repeatable("-script" , "EXPORTER" , "Runs an exporter script, a path or a name in program/scripts/exporters; it names its own file.")
			.option("-palettes" , "" , "Also writes the visual palette, and each variant palette, in every format.")
			.option("-hidden-layers" , "" , "Includes hidden layers in the image.")
			.option("-hide-checker" , "" , "Leaves the checkered background out of the image, where nothing is drawn.")
			.option("-nvq" , "" , "Also writes the nonvisual data as NAME.nvq, with an atlas placing each frame in the image.")
			.option("-ctsa" , "" , "Also writes each animation as <animation name>.ctsa.")
			.option("-power-of-two" , "" , "Makes the image's width and height powers of two.")
			.option("-indices" , "" , "Writes palette indices instead of colors.")
			.details("Give at least one of -png, -bmp, -tga, -jpg or -script. Artboards are placed as they are laid out; see -layout.")
			.run(ExportCommands::export);

	}

	private static String export(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Engine engine = context.engine();

		String folderText = invocation.option("-folder") , name = invocation.option("-name");
		if(folderText == null || name == null) throw new CliUsageException("-export needs -folder FOLDER and -name NAME.");
		if(name.isBlank() || name.contains("/") || name.contains("\\")) throw new CliUsageException("-name must be a file name without folders.");
		if(project.getNumberNonCopiedArtboards() == 0 && project.textNotes().isEmpty()) throw new CliException("the project has nothing to export.");

		ArrayList<ExportCallbackAndName> exporters = new ArrayList<>();
		List<String> extensions = new ArrayList<>();
		addFormat(invocation , "-png" , ExportFileTypes.PNG , exporters , extensions);
		addFormat(invocation , "-bmp" , ExportFileTypes.BMP , exporters , extensions);
		addFormat(invocation , "-tga" , ExportFileTypes.TGA , exporters , extensions);
		addFormat(invocation , "-jpg" , ExportFileTypes.JPEG , exporters , extensions);

		List<String> scripts = new ArrayList<>();
		for(String given : invocation.each("-script")) {

			File script = ScriptCommands.findScript(context , given , ScriptType.EXPORTER);
			String refusal = engine.workshopScriptRefusal(script);
			if(refusal != null) throw new CliException(refusal);

			ExportCallback callback = context.editor().scripts().exporter(script);
			if(callback == null) {

				String problem = context.takeScriptErrors();
				throw new CliException(problem != null ? problem : script.getName() + " can't be used as an exporter.");

			}

			//a script adds its own extension to the path it gets, as in the app
			exporters.add(new ExportCallbackAndName(callback , ""));
			scripts.add(script.getName());

		}

		if(exporters.isEmpty()) throw new CliUsageException("give at least one of -png, -bmp, -tga, -jpg or -script.");

		Path folder = context.path(folderText);
		try {

			Files.createDirectories(folder);

		} catch(IOException e) {

			throw new CliException("the folder " + folder + " couldn't be made: " + e.getMessage() , e);

		}

		if(invocation.has("-jpg-quality")) ExportParameters.JPEGQuality(invocation.optionInteger("-jpg-quality" , 1 , 100 , 100));

		boolean palettes = invocation.has("-palettes") , nvq = invocation.has("-nvq") , ctsa = invocation.has("-ctsa");
		//files written before this export don't count as written by it; file times can be a second coarse
		long started = System.currentTimeMillis() - 2000;

		ProjectExporter exporter;
		try {

			exporter = new ProjectExporter(
				engine.renderer() ,
				engine::windowSwapBuffers ,
				project ,
				exporters ,
				folder.toString() + File.separator ,
				name ,
				engine.nanoVG() ,
				engine.windowSize() ,
				palettes ,
				invocation.has("-hidden-layers") ,
				invocation.has("-hide-checker") ,
				nvq ,
				invocation.has("-power-of-two") ,
				!invocation.has("-indices") ,
				ctsa
			);

			exporter.export();
			exporter.awaitPalettes();

		} catch(InterruptedException e) {

			Thread.currentThread().interrupt();
			throw new CliException("the export was interrupted." , e);

		} catch(ExecutionException e) {

			throw new CliException("the export failed: " + e.getCause() , e);

		}

		//the exporter reports failures only in the log, so every file it should have written is checked
		List<String> expected = new ArrayList<>();
		for(String x : extensions) expected.add(name + x);
		if(nvq) expected.add(name + ".nvq");
		//CTSAFile names each file after its animation
		if(ctsa) for(Iterator<Animation> x = project.animations() ; x.hasNext() ; ) expected.add(x.next().name() + ".ctsa");
		if(palettes) {

			List<PaletteSet.Entry> entries = project.paletteSet().entries();
			for(String x : extensions) {

				//named as the exporter names them, with a leading space
				expected.add(" Visual Palette" + x);
				for(int i = 1 ; i < entries.size() ; i++) expected.add(" Visual Palette " + entries.get(i).name() + x);

			}

		}

		StringJoiner written = new StringJoiner(", ") , missing = new StringJoiner(", ");
		for(String x : expected) {

			File file = folder.resolve(x).toFile();
			if(file.isFile() && file.lastModified() >= started) written.add(quote(x));
			else missing.add(quote(x));

		}

		String problem = context.takeScriptErrors();
		if(problem != null) throw new CliException(problem);
		if(missing.length() > 0) throw new CliException("these files weren't written to " + folder + ": " + missing + ". See standard error.");

		String result = "wrote " + written + " to " + folder;
		if(!scripts.isEmpty()) result += "; ran " + String.join(", ", scripts);
		return result;

	}

	private static void addFormat(
		Invocation invocation ,
		String option ,
		ExportFileTypes type ,
		List<ExportCallbackAndName> exporters ,
		List<String> extensions
	) {

		if(!invocation.has(option)) return;
		exporters.add(new ExportCallbackAndName(type.callbackOf() , type.ending));
		extensions.add(type.ending);

	}

}
