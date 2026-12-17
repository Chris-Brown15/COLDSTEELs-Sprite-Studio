package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import cs.csss.editor.Editor;
import cs.csss.editor.ScriptType;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.engine.Pixel;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.steamworks.WorkshopItemData;

/**
 * Commands that run artboard and project scripts and set the color scripts read with {@code editor.currentColor()}. Brush scripts can't
 * be run here, since there is nothing to draw with; exporter scripts are run by {@code -export}.
 */
final class ScriptCommands {

	private static final String AREA = "Scripts";

	private ScriptCommands() {}

	static void register() {

		CliCommands.add(AREA , "-run-script" , "TYPE SCRIPT" , "Runs an artboard or project script; TYPE is artboard or project.")
			.repeatable("-artboard" , "NAME" , "An artboard script runs on this artboard; otherwise on the current one.")
			.option("-artboards" , "all" , "An artboard script runs on every artboard, one after another.")
			.repeatable("-arg" , "VALUE" , "An argument for an artboard script that takes arguments, as typed in the app's dialog.")
			.details(
				"SCRIPT is a path to a .py file, or the name of a script in program/scripts/artboards or program/scripts/projects, or of a " +
				"Steam Workshop script you subscribed to; local scripts come first. A Workshop script runs only if you already agreed to run " +
				"it in the app. Scripts don't run on an artboard whose active layer is nonvisual. Each artboard's change is its own undo step."
			)
			.run(ScriptCommands::runScript);

		CliCommands.add(AREA , "-color" , "COLOR" , "Sets the color scripts read with editor.currentColor(), such as #FF8000FF.")
			.details("Give two hexadecimal digits per channel of the project: #RRGGBBAA, #RRGGBB, #GGAA or #GG. Without alpha the color is opaque.")
			.run(ScriptCommands::color);

	}

	private static String color(CliContext context , Invocation invocation) {

		int channels = context.project().channelsPerPixel();
		byte[] color = Switches.color(invocation.value(0) , "COLOR" , channels);
		context.editor().setSelectedColor(color[0] , color[1] , color[2] , color[3]);
		return "the color is " + currentColor(context.editor() , channels);

	}

	/**
	 * Returns the editor's current color as {@code -color} takes it.
	 *
	 * @param editor the editor
	 * @param channels channels per pixel of the project
	 * @return The color.
	 */
	static String currentColor(Editor editor , int channels) {

		Pixel pixel = editor.selectedColorValues();
		if(!(pixel instanceof ColorPixel color)) return "none";
		return Switches.colorText(color.ur() , color.ug() , color.ub() , color.ua() , channels);

	}

	private static String runScript(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		ScriptType type = switch(invocation.value(0).toLowerCase(Locale.ROOT)) {

			case "artboard" -> ScriptType.ARTBOARD;
			case "project" -> ScriptType.PROJECT;
			case "brush" -> throw new CliException("brush scripts can't be run in the command line mode, since there is nothing to draw with.");
			case "exporter" -> throw new CliException("exporter scripts run when exporting; give them to -export with -script.");
			default -> throw new CliUsageException("TYPE must be artboard or project, not \"" + invocation.value(0) + "\".");

		};

		File script = findScript(context , invocation.value(1) , type);
		String refusal = context.engine().workshopScriptRefusal(script);
		if(refusal != null) throw new CliException(refusal);

		Editor editor = context.editor();
		List<String> arguments = invocation.each("-arg");

		if(type == ScriptType.PROJECT) {

			if(!arguments.isEmpty() || invocation.has("-artboard") || invocation.has("-artboards")) {

				throw new CliUsageException("project scripts take no arguments or artboards.");

			}

			//as in the app, scripts aren't given ways to edit nonvisual data, which follows the NVQ specification
			if(editor.nonVisualLayerActive()) throw new CliException("scripts can't run while the current artboard's active layer is nonvisual.");
			editor.scripts().runProjectScript(editor , script);
			editor.handleEvents();
			String problem = context.takeScriptErrors();
			if(problem != null) throw new CliException(problem);
			return "ran " + script.getName() + " on " + quote(project.name());

		}

		List<Artboard> targets = context.targets(invocation);
		for(Artboard x : targets) if(!x.isActiveLayerVisual()) {

			throw new CliException("scripts can't run on " + quote(x.name) + ", whose active layer is nonvisual. Make a visual layer active first.");

		}

		if(!arguments.isEmpty() && !editor.scripts().takesArguments(script)) {

			String problem = context.takeScriptErrors();
			if(problem != null) throw new CliException(problem);
			context.warn(script.getName() + " takes no arguments, so the given ones are left out.");

		}

		//scripts may read the current artboard, so each runs with its artboard current, as in the app; the current one is put back after
		Artboard previous = project.currentArtboard();
		int ran = 0;
		try {

			for(Artboard artboard : targets) {

				editor.selectArtboard(artboard);
				if(!editor.scripts().runArtboardScript(editor , script , artboard , arguments)) break;
				editor.handleEvents();
				String problem = context.takeScriptErrors();
				if(problem != null) {

					String done = ran == 0 ? "" : " (it already ran on " + ran + " artboard" + (ran == 1 ? "" : "s") + ")";
					throw new CliException("on " + quote(artboard.name) + ": " + problem + done);

				}

				ran++;

			}

		} finally {

			editor.selectArtboard(previous);

		}

		String problem = context.takeScriptErrors();
		if(problem != null) throw new CliException(problem);
		return "ran " + script.getName() + " on " + ran + " artboard" + (ran == 1 ? "" : "s");

	}

	/**
	 * Finds a script: a path to a file, or else a name in {@code program/scripts/<type>}, or else in a subscribed Workshop item of that
	 * type. Local scripts come first, as in the app's script menu. Whether it may run is checked separately, with
	 * {@link cs.csss.engine.Engine#workshopScriptRefusal(File) Engine.workshopScriptRefusal}.
	 *
	 * @param context the session
	 * @param given a path or a script's name
	 * @param type the script's type
	 * @return The script's file.
	 * @throws CliException if there is no such script.
	 */
	static File findScript(CliContext context , String given , ScriptType type) {

		boolean isPath = given.contains("/") || given.contains("\\");
		Path asPath = context.path(given);
		if(isPath || Files.isRegularFile(asPath)) {

			if(!Files.isRegularFile(asPath)) throw new CliException(asPath + " doesn't exist.");
			return asPath.toFile();

		}

		String name = given.toLowerCase(Locale.ROOT).endsWith(".py") ? given.substring(0 , given.length() - 3) : given;
		File local = Path.of("program" , "scripts" , type.associatedFolderName , name + ".py").toAbsolutePath().toFile();
		if(local.isFile()) return local;

		File workshop = findWorkshopScript(name , type);
		if(workshop != null) return workshop;

		throw new CliException(
			"no " + type.associatedFolderName.substring(0 , type.associatedFolderName.length() - 1) + " script is named " + quote(name) +
			" in program/scripts/" + type.associatedFolderName + " or in a subscribed Steam Workshop item."
		);

	}

	/*
	 * Steam installs Workshop items in steamapps/workshop/content/<app ID>/<item ID>, and Sprite Studio in steamapps/common/<folder>, which
	 * is the working folder. An item's tags, which give its script's type, are in the item meta file uploaded with it.
	 */
	private static File findWorkshopScript(String name , ScriptType type) {

		Path common = Path.of("").toAbsolutePath().getParent();
		Path steamapps = common != null ? common.getParent() : null;
		if(steamapps == null) return null;

		File[] items = steamapps.resolve("workshop").resolve("content").resolve(String.valueOf(Engine.STEAM_APP_ID)).toFile().listFiles(File::isDirectory);
		if(items == null) return null;

		for(File item : items) {

			File script = new File(item , name + ".py");
			if(script.isFile() && hasTypeTag(item , type)) return script;

		}

		return null;

	}

	private static boolean hasTypeTag(File item , ScriptType type) {

		File[] metas = item.listFiles((_ , fileName) -> fileName.endsWith(WorkshopItemData.itemFileExtension));
		if(metas == null) return false;

		for(File meta : metas) try {

			if(Arrays.asList(WorkshopItemData.loadItemMeta(meta.getPath())).contains(type.asTagName())) return true;

		} catch(IOException | RuntimeException e) {}

		return false;

	}

}
