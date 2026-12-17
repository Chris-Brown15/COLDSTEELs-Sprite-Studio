package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

import cs.csss.engine.Engine;
import cs.csss.engine.TextRasterizer;
import cs.csss.project.Animation;
import cs.csss.project.AnimationFrame;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;
import cs.csss.project.TileSet;
import cs.csss.project.nvq.FrameData;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.TagTypeDefinition;
import net.ss.tiles.Terrain;
import net.steelsoftworks.nvq.LayerKind;
import net.ss.tiles.TileGroup;
import cs.csss.project.TextNote;
import cs.csss.project.VisualLayer;

/**
 * Commands about the session itself: help, the version, ending the session, undo and redo, and describing the open project.
 */
final class SessionCommands {

	private static final String AREA = "Session";

	private SessionCommands() {}

	static void register() {

		CliCommands.add(AREA , "-help" , "[COMMAND]" , "Lists the commands, or describes one command and its options.")
			.noEngine()
			.takesCommandsAsValues()
			.run(CliHelp::help);

		CliCommands.add(AREA , "-version" , "" , "Prints Sprite Studio's version.")
			.noEngine()
			.run((_ , _) -> "COLDSTEEL's Sprite Studio " + Engine.VERSION_STRING);

		CliCommands.add(AREA , "-quit" , "" , "Ends the session; the commands after it are not run.")
			.noEngine()
			.run((context , _) -> {

				context.quit();
				return null;

			});

		CliCommands.add(AREA , "-undo" , "" , "Undoes the last change, as Ctrl+Z does in the app.")
			.noProject()
			.details("Changes the app can't undo, such as importing an image, can't be undone here either.")
			.run((context , _) -> {

				if(!context.editor().undoStep()) throw new CliException("there is nothing to undo.");
				return null;

			});

		CliCommands.add(AREA , "-redo" , "" , "Redoes the last change undone.")
			.noProject()
			.run((context , _) -> {

				if(!context.editor().redoStep()) throw new CliException("there is nothing to redo.");
				return null;

			});

		CliCommands.add(AREA , "-info" , "" , "Describes the open project: its artboards, layers, animations and text notes, and the fonts.")
			.noProject()
			.details(
				"One line per item. Names are in double quotes. Layers are listed from the top rank down; (active), (hidden) and (locked) " +
				"follow a layer's name when they apply."
			)
			.run(SessionCommands::info);

	}

	private static String info(CliContext context , Invocation invocation) {

		if(!context.hasProject()) context.print("project: none");
		else {

			CSSSProject project = context.project();
			String file = context.projectFile() != null ? " file " + quote(context.projectFile().toString()) : "";
			context.print(String.format(
				"project: %s channels %d palette %dx%d%s" ,
				quote(project.name()) ,
				project.channelsPerPixel() ,
				project.visualPalette().width() ,
				project.visualPalette().height() ,
				file
			));

			Artboard current = project.currentArtboard();
			if(current != null) context.print("current artboard: " + quote(current.name));
			context.print("color: " + ScriptCommands.currentColor(context.editor() , project.channelsPerPixel()));

			for(Iterator<Artboard> x = project.allArtboards() ; x.hasNext() ; ) {

				Artboard artboard = x.next();
				if(project.isCopy(artboard)) continue;
				context.print(artboardLine(artboard));

			}

			for(Iterator<Animation> x = project.animations() ; x.hasNext() ; ) context.print(animationLine(x.next()));

			PaletteSet palettes = project.paletteSet();
			List<PaletteSet.Entry> entries = palettes.entries();
			for(int i = 0 ; i < entries.size() ; i++) context.print(
				"palette: " + quote(entries.get(i).name()) + (i == 0 ? " (primary)" : "") + (i == palettes.shownIndex() ? " (shown)" : "")
			);

			for(Subregion x : palettes.subregions()) context.print(String.format(
				"subregion: %s at %d %d size %dx%d" ,
				quote(x.name()) ,
				x.leftX() ,
				x.bottomY() ,
				x.width() ,
				x.height()
			));

			int index = 0;
			for(TextNote x : project.textNotes()) context.print(String.format(
				"note %d: %s at %d %d" ,
				index++ ,
				quote(x.settings().text().replace("\n" , "\\n")) ,
				x.leftX() ,
				x.bottomY()
			));

			nonvisualLines(context , project);
			tileSetLines(context , project);

		}

		StringJoiner fonts = new StringJoiner(" ");
		for(String x : TextRasterizer.THE_RASTERIZER.fontNames()) fonts.add(quote(x));
		context.print("fonts: " + fonts);
		return null;

	}

	/*
	 * The nonvisual definitions, then each frame's origin, measured from its top left as -set-origin takes it, and its tags.
	 */
	private static void nonvisualLines(CliContext context , CSSSProject project) {

		NonVisualSchema schema = project.nonVisualSchema();
		for(NVQEnumeration x : schema.enumerations()) {

			StringJoiner entries = new StringJoiner(" ");
			for(NVQEnumeration.Entry y : x.entries()) entries.add(y.value() + "=" + quote(y.name()));
			context.print("enumeration: " + quote(x.name()) + " " + entries);

		}

		for(NonVisualLayerPrototype x : schema.layerTypes()) {

			String line = "layer type: " + quote(x.name()) + " " + x.kind().name().toLowerCase(Locale.ROOT) + " " + x.bitWidth() + " bits";
			if(x.enumeration() != null) line += " enumeration " + quote(x.enumeration().name());
			if(!x.bits().isEmpty()) {

				StringJoiner bits = new StringJoiner(" ");
				for(NonVisualLayerPrototype.FlagBit y : x.bits()) bits.add(y.bit() + "=" + quote(y.name()));
				line += " flags " + bits;

			}

			//a scalar type may limit its values to less than its bits hold
			boolean limited = x.kind() == LayerKind.SCALAR && x.hasRange();
			context.print(line + " values " + (limited ? x.min() : x.lowest()) + " to " + (limited ? x.max() : x.highest()));

		}

		for(TagTypeDefinition x : schema.tagTypes()) context.print("tag type: " + quote(x.name()) + " " + x.payloadKind().name().toLowerCase(Locale.ROOT));

		for(Iterator<Artboard> x = project.allArtboards() ; x.hasNext() ; ) {

			Artboard artboard = x.next();
			if(project.isCopy(artboard)) continue;
			FrameData frame = artboard.frameData();
			StringJoiner tags = new StringJoiner(" ");
			for(FrameData.Tag y : frame.tags()) tags.add(quote(y.text()));
			boolean moved = frame.originX() != 0 || frame.originY() != 0;
			if(!moved && frame.tags().isEmpty()) continue;

			double originX = frame.originX() / (double) (1 << 24) , originY = artboard.height() - frame.originY() / (double) (1 << 24);
			context.print(String.format(
				"frame: %s origin %s %s%s" ,
				quote(artboard.name) ,
				number(originX) ,
				number(originY) ,
				frame.tags().isEmpty() ? "" : " tags " + tags
			));

		}

	}

	private static void tileSetLines(CliContext context , CSSSProject project) {

		for(TileSet set : project.getTileSets()) {

			context.print(String.format(
				"tile set: %s cell %dx%d tiles %d groups %d terrains %d" ,
				quote(set.name()) ,
				set.cellWidth() ,
				set.cellHeight() ,
				set.numberTiles() ,
				set.groups().size() ,
				set.terrains().size()
			));

			for(int i = 0 ; i < set.numberTiles() ; i++) {

				EnvironmentTile tile = set.tile(i);
				context.print("tile: " + quote(set.name()) + " " + tile.id() + " " + quote(tile.name()) + " " + tile.width() + "x" + tile.height());

			}

			for(TileGroup x : set.groups()) context.print("group: " + quote(set.name()) + " " + quote(x.name()) + " " + x.columns() + "x" + x.rows() + " tiles " + x.entries().size());
			for(Terrain x : set.terrains()) {

				StringJoiner tiles = new StringJoiner(" ");
				for(Terrain.TerrainTile y : x.tiles()) tiles.add(String.valueOf(y.tileId()));
				context.print("terrain: " + quote(set.name()) + " " + quote(x.name()) + " " + x.tileWidth() + "x" + x.tileHeight() + " tiles " + tiles);

			}

		}

	}

	private static String number(double value) {

		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);

	}

	private static String artboardLine(Artboard artboard) {

		StringJoiner visual = new StringJoiner(" , ");
		for(Iterator<VisualLayer> x = artboard.visualLayers() ; x.hasNext() ; ) visual.add(layer(artboard , x.next()));

		StringJoiner nonvisual = new StringJoiner(" , ");
		for(Iterator<NonVisualLayer> x = artboard.nonVisualLayers() ; x.hasNext() ; ) nonvisual.add(layer(artboard , x.next()));

		String line = String.format(
			"artboard: %s %dx%d at %d %d layers %s" ,
			quote(artboard.name) ,
			artboard.width() ,
			artboard.height() ,
			(int) artboard.leftX() ,
			(int) artboard.bottomY() ,
			visual
		);

		return nonvisual.length() == 0 ? line : line + " nonvisual " + nonvisual;

	}

	private static String layer(Artboard artboard , Layer layer) {

		StringBuilder text = new StringBuilder(quote(layer.name));
		if(artboard.isActiveLayer(layer)) text.append(" (active)");
		if(layer.hiding()) text.append(" (hidden)");
		if(layer.locked()) text.append(" (locked)");
		return text.toString();

	}

	private static String animationLine(Animation animation) {

		float standard = animation.defaultSwapTime().get();
		StringJoiner frames = new StringJoiner(" ");
		for(int i = 0 ; i < animation.numberFrames() ; i++) {

			AnimationFrame frame = animation.getFrame(i);
			//a frame with a time of its own shows it after its name
			String time = frame.timeContainer() == animation.defaultSwapTime() ? "" : " (" + milliseconds(frame.time()) + " ms)";
			frames.add(quote(frame.board().name) + time);

		}

		return String.format(
			"animation: %s %s ms frames %d%s" ,
			quote(animation.name()) ,
			milliseconds(standard) ,
			animation.numberFrames() ,
			animation.numberFrames() > 0 ? ": " + frames : ""
		);

	}

	/**
	 * Writes a time in milliseconds without a fraction when it is whole.
	 *
	 * @param time milliseconds
	 * @return The time as text.
	 */
	static String milliseconds(float time) {

		return time == Math.rint(time) ? String.valueOf((long) time) : String.valueOf(time);

	}

}
