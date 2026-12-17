package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.List;

import cs.csss.editor.RegionClipboard;
import cs.csss.editor.event.AddPaletteEvent;
import cs.csss.editor.event.AddSubregionEvent;
import cs.csss.editor.event.EditSubregionEvent;
import cs.csss.editor.event.ImportToPaletteEvent;
import cs.csss.editor.event.PasteRegionEvent;
import cs.csss.editor.event.RemovePaletteEvent;
import cs.csss.editor.event.RemoveSubregionEvent;
import cs.csss.editor.event.RenamePaletteEvent;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.PaletteArtboard;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;

/**
 * Commands that edit the project's visual palette, as the app's palette editor does: setting cells, variant palettes, subregions, and
 * importing an artboard's colors into a subregion. Cells are named by column X and row Y as the palette stores them, which is how lookups
 * name them; row 0 is the bottom row in the palette editor, and cells (0 , 0) and (1 , 0) hold the checkered background.
 */
final class PaletteCommands {

	private static final String AREA = "Palette";

	private PaletteCommands() {}

	static void register() {

		CliCommands.add(AREA , "-palette-cells" , "" , "Sets cells of the palette to colors, as drawing in the palette editor does.")
			.repeatable("-cell" , "X Y COLOR" , "Sets cell X Y to COLOR, written as -color takes it.")
			.option("-palette" , "NAME" , "Edits this palette, the primary or a variant; the primary by default.")
			.details("All the cells set by one command are one undo step.")
			.run(PaletteCommands::cells);

		CliCommands.add(AREA , "-add-palette" , "NAME" , "Adds a variant palette, a copy of the shown one to recolor.")
			.run((context , invocation) -> {

				PaletteSet set = context.project().paletteSet();
				String name = invocation.value(0);
				checkFreeName(set , name);
				context.push(new AddPaletteEvent(set , name));
				return "added " + quote(name);

			});

		CliCommands.add(AREA , "-rename-palette" , "NAME NEW_NAME" , "Renames a palette.")
			.run((context , invocation) -> {

				PaletteSet set = context.project().paletteSet();
				PaletteSet.Entry entry = entry(set , invocation.value(0));
				String name = invocation.value(1);
				if(name.equals(entry.name())) return quote(name) + " already has that name";
				checkFreeName(set , name);
				context.push(new RenamePaletteEvent(set , entry , name));
				return "renamed " + quote(invocation.value(0)) + " to " + quote(name);

			});

		CliCommands.add(AREA , "-remove-palette" , "NAME" , "Removes a variant palette. If it was shown, the primary is shown.")
			.run((context , invocation) -> {

				PaletteSet set = context.project().paletteSet();
				PaletteSet.Entry entry = entry(set , invocation.value(0));
				if(entry == set.primary()) throw new CliException("the primary palette can't be removed.");
				context.push(new RemovePaletteEvent(set , entry));
				return "removed " + quote(entry.name());

			});

		CliCommands.add(AREA , "-show-palette" , "NAME" , "Shows a palette: artboards are drawn and exported with it.")
			.details("Like choosing the shown palette in the app, this can't be undone.")
			.run((context , invocation) -> {

				PaletteSet set = context.project().paletteSet();
				PaletteSet.Entry entry = entry(set , invocation.value(0));
				int index = set.entries().indexOf(entry);
				context.render(() -> set.show(index));
				return quote(entry.name()) + " is shown";

			});

		CliCommands.add(AREA , "-add-subregion" , "NAME X Y W H" , "Marks a rectangle of the palette, from cell X Y, as a subregion where one part of the art lives.")
			.run((context , invocation) -> {

				CSSSProject project = context.project();
				PaletteSet set = project.paletteSet();
				String name = invocation.value(0);
				if(name.isBlank()) throw new CliUsageException("a subregion's name can't be blank.");
				if(subregionOrNull(set , name) != null) throw new CliException("a subregion is already named " + quote(name) + ".");
				int[] rectangle = rectangle(invocation , 1 , set.primary().palette());
				context.push(new AddSubregionEvent(set , new Subregion(name , rectangle[0] , rectangle[1] , rectangle[2] , rectangle[3])));
				return "added " + quote(name);

			});

		CliCommands.add(AREA , "-edit-subregion" , "NAME" , "Renames a subregion or changes its rectangle; the palette's colors don't move.")
			.option("-name" , "NEW_NAME" , "The subregion's new name.")
			.option("-rect" , "X Y W H" , "The subregion's new rectangle.")
			.run(PaletteCommands::editSubregion);

		CliCommands.add(AREA , "-remove-subregion" , "NAME" , "Removes a subregion; the colors inside it stay as ordinary cells.")
			.run((context , invocation) -> {

				PaletteSet set = context.project().paletteSet();
				Subregion subregion = subregion(set , invocation.value(0));
				context.push(new RemoveSubregionEvent(set , subregion));
				return "removed " + quote(subregion.name());

			});

		CliCommands.add(AREA , "-palette-import" , "ARTBOARD X Y W H" , "Copies the colors of a region of an artboard's active layer into a subregion of the shown palette.")
			.option("-subregion" , "NAME" , "The subregion to copy into, at its top left. Required.")
			.option("-no-remap" , "" , "Leaves the copied pixels pointing at their old cells; by default they point at their new ones.")
			.details("X Y is the region's top left, in pixels from the artboard's top left. A region bigger than the subregion is cut to fit, from its top left.")
			.run(PaletteCommands::importColors);

	}

	private static String cells(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		PaletteSet set = project.paletteSet();
		PaletteSet.Entry entry = invocation.has("-palette") ? entry(set , invocation.option("-palette")) : set.primary();
		ArtboardPalette palette = entry.palette();
		List<List<String>> given = invocation.occurrences("-cell");
		if(given.isEmpty()) throw new CliUsageException("give at least one -cell X Y COLOR.");

		int channels = palette.channelsPerPixel();
		int count = given.size();
		int[] xs = new int[count] , ys = new int[count];
		byte[][] colors = new byte[count][];
		int minX = Integer.MAX_VALUE , minY = Integer.MAX_VALUE , maxX = -1 , maxY = -1;
		for(int i = 0 ; i < count ; i++) {

			List<String> cell = given.get(i);
			xs[i] = Switches.integer(cell.get(0) , "-cell's X" , 0 , palette.width() - 1);
			ys[i] = Switches.integer(cell.get(1) , "-cell's Y" , 0 , palette.height() - 1);
			//the palette editor can't draw on them either
			if(ys[i] == 0 && xs[i] < 2) throw new CliException("cells 0 0 and 1 0 hold the checkered background and can't be set.");
			colors[i] = Switches.color(cell.get(2) , "-cell's COLOR" , channels);
			minX = Math.min(minX , xs[i]);
			minY = Math.min(minY , ys[i]);
			maxX = Math.max(maxX , xs[i]);
			maxY = Math.max(maxY , ys[i]);

		}

		PaletteArtboard canvas = entry.canvas();
		int width = maxX - minX + 1 , height = maxY - minY + 1 , left = minX , bottom = minY;
		//pixel X Y of the palette's canvas is cell X Y, so pasting colors onto it sets the cells, with undo, as the palette editor's brushes do
		LookupPixel[][] grid = context.render(() -> {

			LookupPixel[][] made = new LookupPixel[height][width];
			for(int i = 0 ; i < count ; i++) {

				ChannelBuffer color = new ChannelBuffer();
				color.set(colors[i][0] , colors[i][1] , colors[i][2] , colors[i][3]);
				made[ys[i] - bottom][xs[i] - left] = canvas.putInPalette(color);

			}

			return made;

		});

		context.push(new PasteRegionEvent(canvas , left , bottom , grid));
		refreshBlends(context , project , entry);
		return "set " + count + " cell" + (count == 1 ? "" : "s") + " of " + quote(entry.name());

	}

	private static String editSubregion(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		PaletteSet set = project.paletteSet();
		Subregion subregion = subregion(set , invocation.value(0));
		if(!invocation.has("-name") && !invocation.has("-rect")) throw new CliUsageException("give -name NEW_NAME or -rect X Y W H.");

		String name = invocation.option("-name" , subregion.name());
		if(name.isBlank()) throw new CliUsageException("a subregion's name can't be blank.");
		Subregion named = subregionOrNull(set , name);
		if(named != null && named != subregion) throw new CliException("another subregion is already named " + quote(name) + ".");

		int[] rectangle = {subregion.leftX() , subregion.bottomY() , subregion.width() , subregion.height()};
		if(invocation.has("-rect")) {

			ArtboardPalette palette = set.primary().palette();
			List<String> values = invocation.optionValues("-rect");
			rectangle = rectangle(values.get(0) , values.get(1) , values.get(2) , values.get(3) , palette);

		}

		context.push(new EditSubregionEvent(set , subregion , name , rectangle[0] , rectangle[1] , rectangle[2] , rectangle[3]));
		return "changed " + quote(name);

	}

	private static String importColors(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		PaletteSet set = project.paletteSet();
		Artboard artboard = context.artboard(invocation.value(0));
		String subregionName = invocation.option("-subregion");
		if(subregionName == null) throw new CliUsageException("give -subregion NAME, the subregion to copy into.");
		Subregion region = subregion(set , subregionName);
		if(!artboard.isActiveLayerVisual()) throw new CliException(quote(artboard.name) + "'s active layer is nonvisual; colors are copied from visual layers.");

		int x = invocation.integer(1 , "X" , 0 , artboard.width() - 1) , y = invocation.integer(2 , "Y" , 0 , artboard.height() - 1);
		int width = invocation.integer(3 , "W" , 1 , artboard.width() - x) , height = invocation.integer(4 , "H" , 1 , artboard.height() - y);
		//the rows are counted from the bottom, and the region is measured from the artboard's top left
		int bottomY = artboard.height() - y - height;
		boolean remap = !invocation.has("-no-remap");

		//as the editor does, a region bigger than the subregion keeps its top left part, since images are read from the top
		int keptWidth = Math.min(width , region.width()) , keptHeight = Math.min(height , region.height());
		int keptBottomY = bottomY + height - keptHeight;

		PaletteArtboard canvas = set.shown().canvas();
		ImportToPaletteEvent event = context.render(() -> {

			ArtboardPalette palette = canvas.activeLayer().palette();
			ColorPixel[][] colors = RegionClipboard.colorsOf(artboard , x , keptBottomY , keptWidth , keptHeight);
			LookupPixel[][] contents = new LookupPixel[keptHeight][keptWidth];
			boolean any = false;
			for(int row = 0 ; row < keptHeight ; row++) for(int col = 0 ; col < keptWidth ; col++) if(colors[row][col] != null) {

				contents[row][col] = palette.putOrGetColors(colors[row][col]);
				any = true;

			}

			if(!any) return null;
			return new ImportToPaletteEvent(
				canvas ,
				region.leftX() ,
				region.bottomY() + region.height() - keptHeight ,
				contents ,
				new RegionClipboard.Source(artboard , artboard.activeLayer() , x , keptBottomY) ,
				remap
			);

		});

		if(event == null) throw new CliException("the region of " + quote(artboard.name) + "'s active layer has no pixels.");
		context.push(event);
		refreshBlends(context , project , set.shown());
		return "copied " + keptWidth + " x " + keptHeight + " pixels of " + quote(artboard.name) + " into " + quote(region.name()) + (remap ? ", pointing them at their new cells" : "");

	}

	/*
	 * Blended colors are made from the shown palette's colors, so they are worked out again, as when the palette editor closes.
	 */
	private static void refreshBlends(CliContext context , CSSSProject project , PaletteSet.Entry edited) {

		if(edited != project.paletteSet().shown()) return;
		context.render(() -> project.refreshArtboardsAfterPaletteEdit(project.visualPalette()));

	}

	private static PaletteSet.Entry entry(PaletteSet set , String name) {

		for(PaletteSet.Entry x : set.entries()) if(x.name().equals(name)) return x;
		throw CliContext.notFound("no palette is named " + quote(name) , name , set.entries().stream().map(PaletteSet.Entry::name).toList());

	}

	private static void checkFreeName(PaletteSet set , String name) {

		if(name.isBlank()) throw new CliUsageException("a palette's name can't be blank.");
		for(PaletteSet.Entry x : set.entries()) if(x.name().equals(name)) throw new CliException("a palette is already named " + quote(name) + ".");

	}

	private static Subregion subregionOrNull(PaletteSet set , String name) {

		for(Subregion x : set.subregions()) if(x.name().equals(name)) return x;
		return null;

	}

	private static Subregion subregion(PaletteSet set , String name) {

		Subregion subregion = subregionOrNull(set , name);
		if(subregion == null) throw CliContext.notFound("no subregion is named " + quote(name) , name , set.subregions().stream().map(Subregion::name).toList());
		return subregion;

	}

	private static int[] rectangle(Invocation invocation , int first , ArtboardPalette palette) {

		return rectangle(invocation.value(first) , invocation.value(first + 1) , invocation.value(first + 2) , invocation.value(first + 3) , palette);

	}

	//a subregion's rectangle, as X Y W H in cells, which must lie in the palette
	private static int[] rectangle(String x , String y , String width , String height , ArtboardPalette palette) {

		int left = Switches.integer(x , "X" , 0 , palette.width() - 1) , bottom = Switches.integer(y , "Y" , 0 , palette.height() - 1);
		int w = Switches.integer(width , "W" , 1 , palette.width() - left) , h = Switches.integer(height , "H" , 1 , palette.height() - bottom);
		return new int[] {left , bottom , w , h};

	}

}
