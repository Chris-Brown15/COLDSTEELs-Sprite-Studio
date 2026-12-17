package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.List;
import java.util.Locale;

import cs.csss.editor.event.AddTextNoteEvent;
import cs.csss.editor.event.EditTextNoteEvent;
import cs.csss.editor.event.MoveTextNoteEvent;
import cs.csss.editor.event.PasteRegionEvent;
import cs.csss.editor.event.RemoveTextNoteEvent;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.TextRasterizer;
import cs.csss.engine.TextSettings;
import cs.csss.engine.TextSettings.Alignment;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.TextNote;

/**
 * Commands that rasterize text into an artboard or place it as a floating note, as the app's Add Text dialogue does, and edit, move and
 * remove notes. Notes are named by their index, which {@code -info} lists.
 */
final class TextCommands {

	private static final String AREA = "Text";

	//the limits of the app's text dialogue
	private static final int MAX_SIZE = 512 , MAX_SPACING = 256;

	private TextCommands() {}

	static void register() {

		style(CliCommands.add(AREA , "-text" , "TEXT" , "Rasterizes text into an artboard's active layer, or places it as a floating text note."))
			.option("-into" , "ARTBOARD X Y" , "Draws the text into the artboard, its top left X and Y pixels from the artboard's top left.")
			.option("-note" , "X Y" , "Places the text as a note, its bottom left at world position X Y, where y grows upward.")
			.details("Give -into or -note. \\n in TEXT starts a new line. Text drawn into an artboard is one undo step, like a paste.")
			.run(TextCommands::text);

		style(CliCommands.add(AREA , "-edit-note" , "INDEX [TEXT]" , "Changes a text note's text, or how it looks."))
			.run(TextCommands::editNote);

		CliCommands.add(AREA , "-move-note" , "INDEX X Y" , "Moves a text note's bottom left to world position X Y.")
			.run((context , invocation) -> {

				TextNote note = note(context , invocation);
				int x = invocation.integer(1 , "X" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
				int y = invocation.integer(2 , "Y" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
				context.push(new MoveTextNoteEvent(note , note.leftX() , note.bottomY() , x , y));
				return "moved note " + invocation.value(0) + " to " + x + " " + y;

			});

		CliCommands.add(AREA , "-remove-note" , "INDEX" , "Removes a text note.")
			.run((context , invocation) -> {

				TextNote note = note(context , invocation);
				context.push(new RemoveTextNoteEvent(context.project() , note));
				return "removed note " + invocation.value(0);

			});

	}

	private static CliCommand style(CliCommand command) {

		return command
			.option("-font" , "FONT" , "A font in assets/fonts, as -info lists them; the first one by default.")
			.option("-size" , "N" , "Size in pixels, 1 to 512; 16 by default.")
			.option("-text-color" , "COLOR" , "The text's color, written as -color takes it; the current color by default.")
			.option("-align" , "HOW" , "left, center or right, for text of several lines; left by default.")
			.option("-line-spacing" , "N" , "Pixels added between lines, -256 to 256; 0 by default.")
			.option("-cutoff" , "N" , "How covered a pixel must be to be drawn, 1 to 255; 128 by default.");

	}

	private static String text(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		boolean into = invocation.has("-into") , asNote = invocation.has("-note");
		if(into == asNote) throw new CliUsageException("give -into ARTBOARD X Y or -note X Y.");

		int channels = project.channelsPerPixel();
		TextSettings settings = settings(context , invocation , defaults(context , channels) , text(invocation.value(0)));
		boolean[][] pixels = rasterize(settings);

		if(asNote) {

			List<String> position = invocation.optionValues("-note");
			int x = Switches.integer(position.get(0) , "-note's X" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
			int y = Switches.integer(position.get(1) , "-note's Y" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
			TextNote note = context.render(() -> new TextNote(settings , x , y , channels));
			context.push(new AddTextNoteEvent(project , note));
			return "placed note " + (project.textNotes().size() - 1) + " at " + x + " " + y;

		}

		List<String> target = invocation.optionValues("-into");
		Artboard artboard = context.artboard(target.get(0));
		int x = Switches.integer(target.get(1) , "-into's X" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		int y = Switches.integer(target.get(2) , "-into's Y" , Integer.MIN_VALUE / 2 , Integer.MAX_VALUE / 2);
		if(!artboard.isActiveLayerVisual()) throw new CliException(quote(artboard.name) + "'s active layer is nonvisual; text is drawn into visual layers.");

		//the rows are from the bottom, and X Y is the text's top left measured from the artboard's top left
		int height = pixels.length , width = pixels[0].length;
		int bottomY = artboard.height() - y - height;
		ColorPixel[][] colors = TextRasterizer.colors(pixels , settings.colorFor(channels));
		LookupPixel[][] lookups = context.render(() -> {

			LookupPixel[][] made = new LookupPixel[height][width];
			for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

				if(colors[row][col] != null) made[row][col] = artboard.putInPalette(colors[row][col]);

			}

			return made;

		});

		try {

			context.push(new PasteRegionEvent(artboard , x , bottomY , lookups));

		} catch(IllegalArgumentException e) {

			throw new CliException("the text, " + width + " x " + height + " at " + x + " " + y + ", doesn't overlap " + quote(artboard.name) + ".");

		}

		return "drew " + width + " x " + height + " text into " + quote(artboard.name) + " at " + x + " " + y;

	}

	private static String editNote(CliContext context , Invocation invocation) {

		TextNote note = note(context , invocation);
		String text = invocation.value(1) != null ? text(invocation.value(1)) : note.settings().text();
		TextSettings settings = settings(context , invocation , note.settings() , text);
		if(settings.equals(note.settings())) return "note " + invocation.value(0) + " is already like that";

		rasterize(settings);
		context.push(new EditTextNoteEvent(note , settings));
		return "changed note " + invocation.value(0);

	}

	/*
	 * The text dialogue's defaults: the first font, size 16, the current color, no extra spacing, left aligned.
	 */
	private static TextSettings defaults(CliContext context , int channels) {

		List<String> fonts = TextRasterizer.THE_RASTERIZER.fontNames();
		if(fonts.isEmpty()) throw new CliException("no fonts were found in assets/fonts. Add a .ttf or .otf file there to use text.");
		int color = TextSettings.colorOf((ColorPixel) context.editor().selectedColorValues() , channels);
		return new TextSettings("" , fonts.get(0) , 16 , color , 0 , Alignment.LEFT , TextSettings.DEFAULT_CUTOFF);

	}

	private static TextSettings settings(CliContext context , Switches switches , TextSettings base , String text) {

		String font = switches.option("-font" , base.font());
		if(!TextRasterizer.THE_RASTERIZER.hasFont(font)) throw new CliException("no font is named " + quote(font) + "; -info lists the fonts.");

		int size = switches.optionInteger("-size" , 1 , MAX_SIZE , base.size());
		int lineSpacing = switches.optionInteger("-line-spacing" , -MAX_SPACING , MAX_SPACING , base.lineSpacing());
		int cutoff = switches.optionInteger("-cutoff" , 1 , 255 , base.cutoff());

		int color = base.color();
		if(switches.has("-text-color")) {

			int channels = context.project().channelsPerPixel();
			byte[] given = Switches.color(switches.option("-text-color") , "-text-color" , channels);
			ChannelBuffer pixel = new ChannelBuffer();
			pixel.set(given[0] , given[1] , given[2] , given[3]);
			color = TextSettings.colorOf(pixel , channels);

		}

		Alignment alignment = base.alignment();
		if(switches.has("-align")) alignment = switch(switches.option("-align").toLowerCase(Locale.ROOT)) {

			case "left" -> Alignment.LEFT;
			case "center" , "centre" -> Alignment.CENTER;
			case "right" -> Alignment.RIGHT;
			default -> throw new CliUsageException("-align must be left, center or right, not \"" + switches.option("-align") + "\".");

		};

		return new TextSettings(text , font , size , color , lineSpacing , alignment , cutoff);

	}

	private static boolean[][] rasterize(TextSettings settings) {

		if(settings.text().isEmpty()) throw new CliUsageException("the text is empty.");
		boolean[][] pixels = TextRasterizer.THE_RASTERIZER.rasterize(settings);
		if(pixels == null) throw new CliException("this text covers no pixels. Try a bigger -size or a lower -cutoff.");
		return pixels;

	}

	//a command line value can't hold a line break, so \n stands for one
	private static String text(String given) {

		return given.replace("\\n" , "\n");

	}

	private static TextNote note(CliContext context , Invocation invocation) {

		List<TextNote> notes = context.project().textNotes();
		if(notes.isEmpty()) throw new CliException("the project has no text notes.");
		int index = invocation.integer(0 , "INDEX" , 0 , notes.size() - 1);
		return notes.get(index);

	}

}
