package cs.csss.cli;

/**
 * The full reference {@code -verbose -help} prints for each command, beyond its summary and options: what its value words mean where the
 * glossary's meaning doesn't fit, how it is undone, what it prints, its rules, examples and related commands. Kept here, apart from the
 * commands' code, so the reference can be read and kept up to date in one place. {@link CliCommands} checks every command has an undo
 * and an example, that every value word has a meaning, and that every example parses.
 * <p>
 * 	The undo of each command was measured, not assumed: each command was run with {@code -verbose}, which prints the undo steps after it.
 * </p>
 */
final class CliReference {

	private static final String ONE_STEP = "One undo step: -undo reverts it.";
	private static final String NOT_UNDOABLE = "Can't be undone, as in the app.";
	private static final String NOTHING = "Changes nothing in the project, so there is nothing to undo.";
	private static final String PER_ARTBOARD = "One undo step per artboard it changes, in the order changed; each -undo reverts one artboard.";
	private static final String TARGETS =
		"Without -artboard or -artboards all, the current artboard is used; -info shows which that is, and -select-artboard changes it.";
	private static final String WORLD_X = "A world position's x, in pixels; it may be negative.";
	private static final String WORLD_Y = "A world position's y, in pixels, growing upward; it may be negative.";
	private static final String NVQ_COLOR = "A color as #RRGGBB, whatever the project's channels; it is how the value is shown over the art.";

	private CliReference() {}

	static void describe() {

		session();
		projects();
		artboards();
		layers();
		inspect();
		scripts();
		text();
		animations();
		layout();
		breakApart();
		palette();
		nonvisual();
		tileSets();
		export();

	}

	private static CliCommand command(String name) {

		CliCommand command = CliCommands.find(name);
		if(command == null) throw new IllegalStateException("The reference describes " + name + ", which isn't registered.");
		return command;

	}

	private static void session() {

		command("-help")
			.undo(NOTHING)
			.prints("Without COMMAND, the commands by area; with one, its usage and options. With -verbose, the full reference instead.")
			.note("-help works before Sprite Studio starts, so it is fast and needs no OpenGL.")
			.note("-help -verbose describes the -verbose switch; put -verbose first, -verbose -help, for the full reference.")
			.example("-help" , "Lists every command by area.")
			.example("-help -dump" , "Describes -dump and its options.")
			.example("-help -keep-going" , "Describes a general switch.")
			.seeAlso("-info" , "-version");

		command("-version")
			.undo(NOTHING)
			.note("The version is in the ok: line.")
			.example("-version" , "Prints ok: -version: COLDSTEEL's Sprite Studio and the version.")
			.seeAlso("-help");

		command("-quit")
			.undo(NOTHING)
			.note("The project isn't saved; -save first to keep it. In standard input, the lines after -quit aren't read.")
			.example("-quit" , "Ends the session.")
			.seeAlso("-save");

		command("-undo")
			.undo("Is itself undoing: the change moves to the redo steps, so -redo brings it back.")
			.note("Fails when there is nothing to undo. -new-project and -load clear the undo and redo steps.")
			.note("Some commands make one step per artboard or per frame; their references say so.")
			.example("-undo" , "Undoes the last change.")
			.seeAlso("-redo");

		command("-redo")
			.undo("Is itself redoing: the change moves back to the undo steps. A new change clears the redo steps.")
			.note("Fails when there is nothing to redo.")
			.example("-redo" , "Redoes the last change undone.")
			.seeAlso("-undo");

		command("-info")
			.undo(NOTHING)
			.prints(
				"One line per item, starting with what it is: project: (name, channels, palette size, file), current artboard:, color:, " +
				"artboard: (size, world position of its bottom left, visual layers top rank first with (active), (hidden) or (locked), " +
				"and nonvisual layers), animation: (default frame time and frames in order), palette: ((primary), (shown)), subregion:, " +
				"note: (index and text), enumeration:, layer type:, tag type:, frame: (an artboard's origin and tags), tile set:, tile: " +
				"(ID and artboard), group:, terrain:, and fonts:. Names are in double quotes. \"project: none\" when nothing is open."
			)
			.note("Read -info first to learn the names other commands take.")
			.example("-load sprites.ctsp3 -info" , "Opens a project and describes it.")
			.seeAlso("-find-sprites" , "-dump" , "-help");

	}

	private static void projects() {

		command("-new-project")
			.value("W" , "The palette's width in cells, 1 to 256.")
			.value("H" , "The palette's height in cells, 1 to 256.")
			.undo("Can't be undone, and clears the undo and redo steps. The open project is closed without saving.")
			.note("The project is only in memory until -save writes it.")
			.example("-new-project Hero" , "Makes an RGBA project named Hero with a 256 x 256 palette.")
			.example("-new-project Mono -channels 2 -palette 16 16" , "Makes a gray and alpha project with a 16 x 16 palette.")
			.seeAlso("-load" , "-save" , "-new-artboard" , "-import-image");

		command("-load")
			.undo("Can't be undone, and clears the undo and redo steps. The open project is closed without saving.")
			.note("The kind of file is known by its extension. Problems in the file are warnings on standard error; the project still opens.")
			.note("-save with no PATH then writes back to this file, or for a .ctsp2 or .ctsp file to a .ctsp3 file beside it. Load a copy to keep the original safe.")
			.example("-load \"C:\\art\\copy of hero.ctsp3\"" , "Opens a project; quotes are needed for the spaces.")
			.example("-load hero.ctsp3 -info" , "Opens a project from the starting folder and describes it.")
			.seeAlso("-save" , "-info" , "-new-project");

		command("-save")
			.undo("Writes a file, which -undo doesn't touch; the project itself doesn't change.")
			.note("The file is written beside its destination first and then moved into place, so a failed save leaves the old file whole.")
			.note("Fails for a new project with no PATH, a PATH that isn't .ctsp3, or a folder that doesn't exist.")
			.example("-save" , "Saves where the project was loaded from or last saved.")
			.example("-save \"out\\hero result.ctsp3\"" , "Saves a copy under a new name, which -save with no PATH uses from then on.")
			.seeAlso("-load" , "-export");

	}

	private static void artboards() {

		command("-import-image")
			.undo(NOT_UNDOABLE + " -remove-artboard takes it away.")
			.note("Without -name, the artboard is named after the file, extension included, as images dropped on the app are.")
			.note("Any extension case works, and .jpeg is read as JPEG. The colors are added to the palette.")
			.example("-import-image sheet.png" , "Imports sheet.png as an artboard named sheet.png.")
			.example("-import-image \"art\\walk 1.png\" -name Walk1" , "Imports an image under a name of your choosing.")
			.seeAlso("-find-sprites" , "-break-apart" , "-new-artboard");

		command("-new-artboard")
			.undo(ONE_STEP)
			.note("W and H are at most the graphics card's largest texture size, often 16384. The new artboard is empty.")
			.example("-new-artboard 32 32 -name Hero" , "Makes an empty 32 x 32 artboard named Hero.")
			.seeAlso("-import-image" , "-copy-artboard" , "-run-script");

		command("-rename-artboard")
			.undo(ONE_STEP)
			.example("-rename-artboard sheet.png Sheet" , "Renames sheet.png to Sheet.")
			.seeAlso("-info");

		command("-remove-artboard")
			.undo(ONE_STEP)
			.note("It leaves any animation it was a frame of.")
			.example("-remove-artboard \"Old Frame\"" , "Removes the artboard named Old Frame.")
			.seeAlso("-copy-artboard" , "-undo");

		command("-copy-artboard")
			.undo(ONE_STEP)
			.note("The copy has its own layers; changing one doesn't change the other.")
			.example("-copy-artboard Hero -name \"Hero Backup\"" , "Copies Hero before changing it.")
			.seeAlso("-new-artboard" , "-transform-artboard");

		command("-transform-artboard")
			.value("HOW" , "reflect-x (mirror left to right), reflect-y (flip upside down), rotate-90, rotate-180 or rotate-270 (counterclockwise).")
			.undo(ONE_STEP)
			.note("Every layer is transformed, hidden and locked ones too.")
			.example("-transform-artboard Hero reflect-x" , "Mirrors Hero to face the other way.")
			.example("-transform-artboard Hero reflect-y" , "Flips Hero upside down, such as to fix an image imported upside down by an older version.")
			.seeAlso("-copy-artboard");

		command("-select-artboard")
			.undo("Not an undo step; select another artboard to change it back.")
			.note("The current artboard is what -run-script, layer commands and the like use when no -artboard is given.")
			.example("-select-artboard Hero" , "Makes Hero current.")
			.seeAlso("-run-script" , "-info");

	}

	private static void layers() {

		command("-new-layer")
			.undo(NOT_UNDOABLE)
			.note("Every artboard gets the layer, empty and at the lowest rank. Use -layer-rank to move it up.")
			.example("-new-layer Outline" , "Adds a layer named Outline to every artboard.")
			.seeAlso("-layer-rank" , "-active-layer");

		command("-active-layer")
			.undo(PER_ARTBOARD)
			.note(TARGETS)
			.note("Scripts, -text and -palette-import use the active layer, which must be visual for them.")
			.example("-active-layer Outline -artboards all" , "Makes Outline active on every artboard.")
			.seeAlso("-new-layer" , "-run-script");

		command("-hide-layer")
			.undo(PER_ARTBOARD)
			.note(TARGETS)
			.note("Hidden layers aren't exported unless -export is given -hidden-layers, and -dump and -find-sprites leave them out unless read with -layer.")
			.example("-hide-layer Sketch -artboards all" , "Hides the Sketch layer everywhere.")
			.seeAlso("-show-layer" , "-export");

		command("-show-layer")
			.undo(PER_ARTBOARD)
			.note(TARGETS)
			.example("-show-layer Sketch -artboard Hero" , "Shows Sketch on Hero only.")
			.seeAlso("-hide-layer");

		command("-layer-rank")
			.value("RANK" , "The visual layer's place from the top, counted from 0; it must be less than the number of visual layers.")
			.undo(PER_ARTBOARD + " Where the layer wasn't active, making it active is another step.")
			.note(TARGETS)
			.example("-layer-rank Outline 0 -artboards all" , "Moves Outline to the top on every artboard.")
			.seeAlso("-new-layer" , "-active-layer");

	}

	private static void inspect() {

		command("-find-sprites")
			.value("N" , "For -merge-gap, pixels, 0 or more; for -min-pixels, 1 or more.")
			.value("NAME" , "A visual layer's name.")
			.undo(NOTHING)
			.prints(
				"\"sprites: ...\" with the count and the largest box; then for each row \"row R: y, height, how many, and whether " +
				"evenly spaced\" and its \"  sprite K: X Y W H (pixels)\" lines. Then \"grid: W x H from X Y, C x R cells, N of M hold " +
				"a sprite\" and a \"  grid row R: columns ... (sprites ...)\" line per row of cells, or \"grid: none found\". Then " +
				"\"suggest: -break-apart ...\" cutting the grid's cells, and, when every row is evenly spaced, \"suggest by rows: " +
				"-break-apart ...\". Each is ready to run once a -to option is added to each -group."
			)
			.note("Use it instead of guessing positions from a picture: boxes are exact.")
			.note(
				"The grid is found by trying cell sizes from the largest box up to " + InspectCommands.GRID_LIMIT + " pixels, wide and " +
				"tall apart, and keeping those where no box crosses a cell's edge, no cell holds two boxes, and the cells fit on the " +
				"artboard. It prefers a grid starting at 0 0 whose size divides the artboard, then one starting at 0 0, then any; then " +
				"the one with the most cells occupied; then the smallest cells. Sprites needn't be centred in their cells, and rows may " +
				"have empty cells."
			)
			.note(
				"Prefer suggest: (the grid) for animations: every frame is a whole cell, the same size, with the sprite where it was " +
				"drawn. suggest by rows: cuts each row to its widest box, so frame sizes vary between rows. The grid's suggestion " +
				"removes empty cells with -remove-cell, or uses -skip-empty when there are more than " + InspectCommands.REMOVE_CELL_LIMIT + "."
			)
			.note(
				"To split a grid into animations, give one -group per animation, using the grid's size, -columns and the cells listed: " +
				"-offset is the first cell's X Y (the grid's start plus column and row times the cell size), and -add-cell and " +
				"-remove-cell, counted from that first cell, shape the group."
			)
			.note("Pieces of a sprite that don't touch, like a sword held out or a floating effect, are separate pieces; raise -merge-gap until they join, and check with -dump.")
			.note("Over 50,000 pieces is refused, since that is noise or a photograph rather than sprites.")
			.example("-import-image sheet.png -name Sheet -find-sprites Sheet" , "Imports a sheet and lists its sprites.")
			.example("-find-sprites Sheet -merge-gap 2 -min-pixels 4" , "Joins parts up to 2 pixels apart and ignores specks.")
			.example("-find-sprites Sheet -region 0 0 128 32" , "Looks only at the sheet's first 32 rows.")
			.seeAlso("-dump" , "-break-apart" , "-import-image");

		command("-dump")
			.value("NAME" , "A visual layer's name.")
			.undo(NOTHING)
			.prints(
				"\"dump: ARTBOARD X Y W H ...\" with the number of colors and characters per pixel; \"key: <symbol> <#RRGGBBAA> (count)\" " +
				"lines, transparent first; ruler lines of column numbers (the tens and higher digits above, the ones digit below); then " +
				"one line per row: its Y, a space, and one symbol (or two) per pixel."
			)
			.note("Read the ruler from the top line down: a column's number is its digits stacked. Row numbers are on the left.")
			.note("The limit keeps a dump small enough to read. Use -find-sprites first to find a sprite's box, then dump only that box.")
			.note("A pixel nothing covers and a fully transparent pixel are both \".\". Translucent pixels are printed as stored, which is how the app shows them.")
			.example("-dump Hero" , "Prints the whole of a small artboard.")
			.example("-dump Sheet -region 24 0 24 32" , "Prints one cell of a sheet.")
			.example("-dump Sheet -region 0 0 64 64 -trim" , "Prints the art in the top left 64 x 64, cropped to it.")
			.seeAlso("-find-sprites" , "-info");

	}

	private static void scripts() {

		command("-run-script")
			.value("TYPE" , "artboard, for a script that changes an artboard's active layer, or project, for one that works on the whole project.")
			.value("SCRIPT" , "A .py file's path, or a script's name with or without .py.")
			.value("VALUE" , "One argument, as text, in the order the script expects; quote it if it has spaces.")
			.undo("For an artboard script, " + PER_ARTBOARD.substring(0 , 1).toLowerCase() + PER_ARTBOARD.substring(1) + " A project script is one step.")
			.note("Scripts are looked up in program/scripts/artboards or program/scripts/projects, then in your subscribed Steam Workshop items. Brush scripts can't run here, and exporter scripts are given to -export with -script.")
			.note("Scripts must declare the scripting API version they were written for. A script that raises an error fails the command, and its traceback is on standard error; artboards done before it keep their change.")
			.note("A script reads the color set with -color through editor.currentColor().")
			.example("-run-script artboard GrayGradient -artboards all" , "Runs a script on every artboard.")
			.example("-color #FF8000 -run-script artboard ColoredGradient -artboard Hero" , "Sets the color a script reads, then runs it on Hero.")
			.example("-run-script artboard C:\\scripts\\outline.py -arg 2 -arg \"dark red\"" , "Runs a script from a path with two arguments.")
			.seeAlso("-color" , "-active-layer" , "-select-artboard" , "-export");

		command("-color")
			.undo("Not an undo step; set it again to change it.")
			.note("It is also the default color of -text.")
			.example("-color #FF8000FF" , "Sets an opaque orange.")
			.example("-color #00000080" , "Sets black at half opacity.")
			.seeAlso("-run-script" , "-text");

	}

	private static void text() {

		String font = "A font's name, as -info lists them after fonts:. Fonts are .ttf and .otf files in assets/fonts.";
		String align = "left, center or right.";

		command("-text")
			.value("FONT" , font)
			.value("HOW" , align)
			.value("X" , "For -into, pixels from the artboard's left edge to the text's left; it may be negative to start off the artboard. For -note, " + WORLD_X.substring(0 , 1).toLowerCase() + WORLD_X.substring(1))
			.value("Y" , "For -into, pixels from the artboard's top edge to the text's top, growing downward. For -note, " + WORLD_Y.substring(0 , 1).toLowerCase() + WORLD_Y.substring(1))
			.undo(ONE_STEP)
			.note("With -into, the text is drawn as pixels into the artboard's active layer, which must be visual, and the parts off the artboard are cut off. The text's colors are added to the palette.")
			.note("With -note, the text floats over the project as a note, which isn't part of any artboard and is exported where it sits.")
			.note("A pixel is drawn where the font covers at least -cutoff out of 255 of it, so text stays crisp. Small sizes suit pixel fonts best.")
			.example("-text \"HP 10\" -size 8 -text-color #FFFFFF -into HUD 2 2" , "Draws white 8 pixel text 2 pixels in from HUD's top left.")
			.example("-text \"Line one\\nLine two\" -align center -into Sign 0 4" , "Draws two centered lines.")
			.example("-text \"TODO: fix feet\" -note 0 40" , "Places a note in the world.")
			.seeAlso("-edit-note" , "-color" , "-info");

		command("-edit-note")
			.value("FONT" , font)
			.value("HOW" , align)
			.undo(ONE_STEP)
			.note("Only what is given changes; give TEXT, options, or both.")
			.example("-edit-note 0 \"New text\"" , "Changes note 0's text.")
			.example("-edit-note 0 -size 24 -text-color #FF0000" , "Makes note 0 bigger and red.")
			.seeAlso("-text" , "-move-note" , "-remove-note");

		command("-move-note")
			.value("X" , WORLD_X)
			.value("Y" , WORLD_Y)
			.undo(ONE_STEP)
			.example("-move-note 0 100 -20" , "Moves note 0's bottom left to world position 100 -20.")
			.seeAlso("-text" , "-edit-note");

		command("-remove-note")
			.undo(ONE_STEP)
			.example("-remove-note 0" , "Removes the first note -info lists.")
			.seeAlso("-text");

	}

	private static void animations() {

		command("-new-animation")
			.undo(ONE_STEP)
			.example("-new-animation Walk -add-frames Walk -artboard W1 -artboard W2" , "Makes an animation and gives it two frames.")
			.seeAlso("-add-frames" , "-frame-time" , "-break-apart");

		command("-rename-animation")
			.undo(ONE_STEP)
			.example("-rename-animation Walk \"Walk Left\"" , "Renames Walk.")
			.seeAlso("-info");

		command("-delete-animation")
			.undo(NOT_UNDOABLE)
			.example("-delete-animation Walk" , "Deletes Walk; its artboards stay.")
			.seeAlso("-new-animation");

		command("-add-frames")
			.undo("One undo step per frame added; each -undo removes one frame, the last first.")
			.note("Every artboard is checked first, and the command fails, adding nothing, if one is missing, already a frame of this animation, or given twice. An artboard may be a frame of several animations.")
			.example("-add-frames Walk -artboard W1 -artboard W2 -artboard W3" , "Adds three frames in that order.")
			.seeAlso("-remove-frame" , "-move-frame" , "-break-apart");

		command("-remove-frame")
			.undo(ONE_STEP + " The frame comes back without the artboards being arranged again, as in the app; -arrange fixes the layout.")
			.example("-remove-frame Walk 0" , "Removes Walk's first frame.")
			.seeAlso("-add-frames" , "-arrange");

		command("-move-frame")
			.value("FROM" , "The frame's index now, from 0.")
			.value("TO" , "The index it moves to, from 0.")
			.undo(NOT_UNDOABLE + " Move it back to undo it.")
			.example("-move-frame Walk 3 0" , "Makes the fourth frame the first.")
			.seeAlso("-add-frames");

		command("-frame-time")
			.value("MS" , "Milliseconds, 0 or more; fractions such as 120.5 are allowed.")
			.value("INDEX" , "A frame's index, from 0.")
			.undo(NOT_UNDOABLE)
			.note("Exported .ctsa files carry these times.")
			.example("-frame-time Walk 100" , "Every frame of Walk shows for 100 ms unless it has its own time.")
			.example("-frame-time Walk 250 -frame 3" , "Holds the fourth frame for 250 ms.")
			.seeAlso("-export");

	}

	private static void layout() {

		String freemove = "Lasts until the artboards are arranged again, which -arrange, -layout and many changes do, so move right before -export.";

		command("-layout")
			.undo(NOT_UNDOABLE + " Give the old values to go back; the ok: line shows them.")
			.note("The layout decides where artboards sit in an exported image: animations in rows, loose artboards around them.")
			.example("-layout -gap 2 -loose-gap 2 -row-gap 2" , "Packs everything 2 pixels apart.")
			.example("-layout" , "Arranges again and prints the current settings.")
			.seeAlso("-arrange" , "-append-to-top-row" , "-export");

		command("-append-to-top-row")
			.undo(NOT_UNDOABLE + " Give the other of on or off to change it back.")
			.note("Give -artboard or -animation, one of them. An artboard in an animation moves with it; append the animation.")
			.example("-append-to-top-row on -animation Idle" , "Puts Idle after the top row.")
			.seeAlso("-layout" , "-arrange");

		command("-move-artboard")
			.value("X" , WORLD_X)
			.value("Y" , WORLD_Y)
			.undo(NOT_UNDOABLE)
			.note(freemove)
			.note("Only loose artboards, ones in no animation, can be moved; move an animation with -move-animation. -info gives each artboard's world position.")
			.example("-move-artboard Logo 0 64" , "Puts Logo's bottom left at world position 0 64.")
			.seeAlso("-move-animation" , "-export" , "-info");

		command("-move-animation")
			.value("X" , WORLD_X)
			.value("Y" , WORLD_Y)
			.undo(NOT_UNDOABLE)
			.note(freemove)
			.example("-move-animation Walk 0 0" , "Moves Walk so its first frame's bottom left is at the world origin.")
			.seeAlso("-move-artboard" , "-export");

		command("-arrange")
			.undo(NOT_UNDOABLE)
			.note("Undoes -move-artboard and -move-animation.")
			.example("-arrange" , "Puts every artboard back in its place.")
			.seeAlso("-layout");

	}

	private static void breakApart() {

		command("-break-apart")
			.value("N" , "For -count and -columns, 1 or more; for -gap and -line-gap, pixels, 0 or more; for -to-set-of-group, an earlier group's number, from 1.")
			.value("W" , "A selector's width in pixels.")
			.value("H" , "A selector's height in pixels.")
			.value("HOW" , "Where the group starts, before -offset moves it: offset, the source's top left (the default, and the only choice for the first group); after-previous, on the line of the previous group's last selector, after it; beside-previous, on the previous group's top row, right of its widest row, so the group grows downward beside it; new-row, the start of a new row, below the previous row (right below the group that started it, if that group has -columns).")
			.value("X" , "Pixels right from where -start places the group, or selector steps with -offset-in-sizes; it may be negative.")
			.value("Y" , "Pixels down from where -start places the group, or line steps with -offset-in-sizes; it may be negative.")
			.value("ROW" , "A line of the group's grid, from 0 at its first selector.")
			.value("COLUMN" , "A column of the group's grid, from 0 at its first selector.")
			.value("NAME" , "For -to-animation and -to-new-tile-set, the name to give; for -to-tile-set, an existing tile set's name; for -group-name, the picker group's name, unused in its set.")
			.undo("One undo step for the whole break apart, its new animations and tile sets included.")
			.note("A group is a run of same-sized selectors laid out left to right from where it starts, each cutting one new artboard. Without -columns a line wraps at the source's right edge; with it, after N selectors.")
			.note("Fails, changing nothing, if a selector runs off the source, if groups' destinations clash, or if tiles break a tile set's size rule (every tile's sides are whole multiples of the smallest tile's).")
			.note("-find-sprites works out the groups for a sheet and prints them as a suggest: line.")
			.note("New artboards are named after the source and numbered: Sheet 1, Sheet 2, and so on.")
			.note("A group sent to a tile set also becomes a picker group of that set, which the Tiles brush offers as a palette of tiles laid out as they were on the sheet. It is named after the source and the group's number (Sheet 1 for the first group) unless -group-name names it. A -group-name must not be used by a group the set already has, or by another group of this break apart that adds to the same set. -rename-tile-group renames it afterwards.")
			.example("-break-apart Sheet -group -count 8 -size 32 32 -to-animation Run" , "Cuts the top row into eight 32 x 32 frames of a new animation.")
			.example("-break-apart Sheet -remove-source -group -count 4 -size 24 24 -gap 2 -offset 1 1 -to-animation Idle -group -count 6 -size 24 24 -gap 2 -start new-row -line-gap 2 -to-animation Walk" ,
				"Cuts two rows into two animations, with 2 pixel gaps, then removes the sheet.")
			.example(
				"-break-apart Sheet -group -count 8 -size 64 64 -columns 8 -offset 0 0 -to-animation Idle -group -count 4 -size 64 64 -columns 4 -offset 0 192 -to-animation Hit" ,
				"After -find-sprites reported a 64 x 64 grid from 0 0: cuts grid row 0 into Idle and the first four cells of grid row 3 into Hit."
			)
			.example("-break-apart Tiles -skip-empty -group -count 64 -size 16 16 -columns 8 -to-new-tile-set Ground" , "Cuts an 8 x 8 grid of 16 pixel tiles into a new tile set, skipping empty cells.")
			.example(
				"-break-apart Castle -skip-empty -group -count 24 -size 16 16 -columns 6 -to-new-tile-set Castle -group-name Walls -group -count 12 -size 16 16 -columns 6 -start new-row -to-set-of-group 1 -group-name Towers" ,
				"Cuts two blocks of tiles into one new set, as two picker groups named Walls and Towers."
			)
			.seeAlso("-find-sprites" , "-dump" , "-new-animation" , "-add-tile" , "-rename-tile-group");

	}

	private static void palette() {

		String cellX = "A palette column, from 0 at the left.";
		String cellY = "A palette row, from 0 at the bottom, as the palette editor shows it.";

		command("-palette-cells")
			.value("X" , cellX)
			.value("Y" , cellY)
			.value("NAME" , "A palette's name, as -info lists them.")
			.undo(ONE_STEP + " All the cells one command sets are one step.")
			.note("Every pixel that uses a cell changes color at once: this recolors art without touching it.")
			.note("Cells 0 0 and 1 0 hold the checkered background and can't be set.")
			.note("Editing a variant palette recolors the art only while that palette is shown.")
			.example("-palette-cells -cell 2 0 #FF0000 -cell 3 0 #00FF00" , "Sets two cells of the primary palette.")
			.example("-palette-cells -palette Night -cell 2 0 #203060" , "Sets a cell of the Night variant.")
			.seeAlso("-add-palette" , "-show-palette" , "-palette-import");

		command("-add-palette")
			.undo(ONE_STEP)
			.note("The new palette isn't shown until -show-palette.")
			.example("-add-palette Night -palette-cells -palette Night -cell 2 0 #102040 -show-palette Night" , "Makes a night version of the colors and shows it.")
			.seeAlso("-show-palette" , "-palette-cells" , "-export");

		command("-rename-palette")
			.undo(ONE_STEP)
			.example("-rename-palette Night Dusk" , "Renames a palette.")
			.seeAlso("-info");

		command("-remove-palette")
			.undo(ONE_STEP)
			.note("The primary palette can't be removed.")
			.example("-remove-palette Night" , "Removes the Night variant.")
			.seeAlso("-add-palette");

		command("-show-palette")
			.undo(NOT_UNDOABLE + " Show the previous palette to go back.")
			.note("-export writes the art in the shown palette's colors; -export -palettes also writes every palette.")
			.example("-show-palette Night -export -folder out -name night -png" , "Exports the art in the Night colors.")
			.seeAlso("-add-palette" , "-export");

		command("-add-subregion")
			.value("X" , "The left column of the rectangle, from 0.")
			.value("Y" , "The bottom row of the rectangle, from 0 at the palette's bottom.")
			.value("W" , "The rectangle's width in cells.")
			.value("H" , "The rectangle's height in cells.")
			.undo(ONE_STEP)
			.example("-add-subregion Skin 0 8 8 4" , "Marks an 8 x 4 block of cells for skin colors.")
			.seeAlso("-palette-import" , "-edit-subregion");

		command("-edit-subregion")
			.value("X" , "The left column of the new rectangle, from 0.")
			.value("Y" , "The bottom row of the new rectangle, from 0 at the palette's bottom.")
			.value("W" , "The new rectangle's width in cells.")
			.value("H" , "The new rectangle's height in cells.")
			.undo(ONE_STEP)
			.note("Give -name, -rect or both.")
			.example("-edit-subregion Skin -name Skin2 -rect 0 8 8 8" , "Renames Skin and makes it 8 x 8 cells.")
			.seeAlso("-add-subregion" , "-remove-subregion");

		command("-remove-subregion")
			.undo(ONE_STEP)
			.example("-remove-subregion Skin" , "Removes the Skin subregion.")
			.seeAlso("-add-subregion");

		command("-palette-import")
			.value("NAME" , "A subregion's name, as -info lists them.")
			.undo(ONE_STEP)
			.note("The region's pixels' colors are written into the subregion's cells, and by default the pixels then use those cells, so editing the cells recolors the art.")
			.note("The artboard's active layer must be visual, and the region must have pixels.")
			.example("-palette-import Hero 0 0 8 4 -subregion Skin" , "Copies the colors of Hero's top left 8 x 4 pixels into Skin.")
			.seeAlso("-add-subregion" , "-palette-cells");

	}

	private static void nonvisual() {

		command("-new-enumeration")
			.value("VALUE" , "The entry's number.")
			.value("COLOR" , NVQ_COLOR)
			.undo(NOT_UNDOABLE)
			.note("The entries are checked as the app's dialog checks them, and the command fails with the reason.")
			.example("-new-enumeration Material -entry 0 Stone #808080 -entry 1 Wood #8B5A2B" , "Defines two named values.")
			.seeAlso("-new-layer-type" , "-new-tag-type");

		command("-new-layer-type")
			.value("KIND" , "enumerated (each texel holds an enumeration entry), flags (each bit is a named on or off), or scalar (a number).")
			.value("N" , "Bits per value, 1 to 64.")
			.value("NAME" , "For the layer type, its name; for -enumeration, an enumeration's name; for -flag, the bit's name.")
			.value("BIT" , "A bit's number, 0 to 63, below -bits.")
			.value("COLOR" , NVQ_COLOR)
			.value("MIN" , "The lowest value allowed.")
			.value("MAX" , "The highest value allowed.")
			.undo(NOT_UNDOABLE)
			.note("Nonvisual layers hold data for a game, such as collision or material, per texel. Every artboard gets a layer of the type.")
			.note("The definition is checked as the app's dialog checks it, and fails with the reason.")
			.example("-new-layer-type Solid flags -bits 2 -flag 0 Wall #FF0000 -flag 1 Water #0000FF" , "Defines a two-flag layer.")
			.example("-new-layer-type Ground enumerated -bits 2 -enumeration Material" , "Defines a layer whose texels are Material entries.")
			.example("-new-layer-type Height scalar -bits 8 -range 0 200" , "Defines a number layer from 0 to 200.")
			.seeAlso("-apply-value" , "-new-enumeration");

		command("-new-tag-type")
			.value("KIND" , "none (a tag alone), integer (a tag with a number), or named (a tag with an enumeration entry).")
			.value("MIN" , "The lowest payload allowed.")
			.value("MAX" , "The highest payload allowed.")
			.undo(NOT_UNDOABLE)
			.note("Tags mark frames for a game, such as the frame a hit lands on.")
			.example("-new-tag-type Hit none" , "Defines a tag with no payload.")
			.example("-new-tag-type Damage integer -range 0 99" , "Defines a tag carrying 0 to 99.")
			.seeAlso("-add-tag" , "-new-enumeration");

		command("-apply-value")
			.value("VALUE" , "A number, an entry's name for an enumerated type, or flag names joined by + for a flags type, such as Wall+Water.")
			.undo("One undo step for every artboard together.")
			.note("Texels \"with art\" are those where a visible visual layer has a pixel that isn't fully transparent.")
			.example("-apply-value Solid Wall" , "Marks every pixel of art as Wall.")
			.example("-apply-value Ground Wood -replace" , "Sets Ground to Wood under all art, replacing values already there.")
			.seeAlso("-new-layer-type" , "-export");

		command("-set-origin")
			.value("X" , "Texels from the artboard's left edge, 0 to its width; fractions such as 7.5 are allowed.")
			.value("Y" , "Texels from the artboard's top edge, 0 to its height, growing downward; fractions are allowed.")
			.undo(ONE_STEP)
			.note("The origin is the point a game places the frame by, such as between the feet. It is written to .nvq files.")
			.example("-set-origin Hero 16 31" , "Puts Hero's origin at the middle of its bottom row on a 32 pixel artboard.")
			.seeAlso("-add-tag" , "-export");

		command("-add-tag")
			.value("PAYLOAD" , "For an integer tag type, a number in its range; for a named one, an entry's name or number; none for a none type.")
			.undo(ONE_STEP)
			.example("-add-tag Attack3 Hit" , "Tags the frame Attack3 with Hit.")
			.example("-add-tag Attack3 Damage 12" , "Tags it with a Damage of 12.")
			.seeAlso("-remove-tag" , "-new-tag-type");

		command("-remove-tag")
			.value("INDEX" , "The tag's index on that artboard, from 0, in the order -info lists them after frame:.")
			.undo(ONE_STEP)
			.example("-remove-tag Attack3 0" , "Removes the first tag of Attack3.")
			.seeAlso("-add-tag" , "-info");

	}

	private static void tileSets() {

		command("-new-tile-set")
			.undo(ONE_STEP)
			.example("-new-tile-set Ground -add-tile Ground Grass1" , "Makes a set and adds a first tile.")
			.seeAlso("-add-tile" , "-break-apart" , "-export-tile-set");

		command("-rename-tile-set")
			.undo(ONE_STEP)
			.example("-rename-tile-set Ground Grassland" , "Renames a set.")
			.seeAlso("-info");

		command("-delete-tile-set")
			.undo(ONE_STEP)
			.example("-delete-tile-set Ground" , "Deletes a set; its artboards stay.")
			.seeAlso("-new-tile-set");

		command("-add-tile")
			.undo(ONE_STEP)
			.note("The size rule: the smallest tile sets the cell size, and every tile's width and height must be whole multiples of it, so a 32 x 16 tile can join 16 x 16 ones but a 24 x 24 can't.")
			.example("-add-tile Ground Grass1" , "Adds the artboard Grass1 as a tile.")
			.seeAlso("-remove-tile" , "-tile-group" , "-terrain");

		command("-remove-tile")
			.undo(ONE_STEP)
			.example("-remove-tile Ground 3" , "Removes tile 3.")
			.seeAlso("-add-tile");

		command("-tile-group")
			.value("COLUMN" , "A grid column, from 0 at the left.")
			.value("ROW" , "A grid row, from 0 at the top.")
			.value("N" , "Cells, 1 to 4096.")
			.undo(ONE_STEP)
			.note("A tile bigger than the cell size covers several cells; entries must stay on the grid and not overlap. Giving a group's name again replaces it.")
			.example("-tile-group Ground Fence -columns 3 -rows 1 -entry 1 0 0 -entry 2 1 0 -entry 3 2 0" , "Lays three tiles out in a row.")
			.seeAlso("-add-tile" , "-rename-tile-group" , "-remove-tile-group");

		command("-rename-tile-group")
			.value("NAME" , "The picker group's current name, as -info lists it after group:.")
			.value("NEW_NAME" , "The new name. It must not be used by another group of the same set.")
			.undo(ONE_STEP)
			.note("Only the name changes; the group's grid and tiles stay as they are. -break-apart names the picker groups it makes after the source and the group's number, such as Castle 1, unless -group-name was given; this renames them afterwards.")
			.example("-rename-tile-group Castle \"Castle 1\" Walls" , "Renames the picker group Castle 1 of the set Castle to Walls.")
			.seeAlso("-info" , "-tile-group" , "-break-apart");

		command("-remove-tile-group")
			.undo(ONE_STEP)
			.example("-remove-tile-group Ground Fence" , "Removes the Fence group.")
			.seeAlso("-tile-group" , "-rename-tile-group");

		command("-terrain")
			.value("COLOR" , "The terrain's color as #RRGGBBAA or #RRGGBB, for the editor's display.")
			.value("W" , "For -tile-size, a width in pixels. In -neighbors, the neighbor to the west.")
			.value("H" , "A height in pixels.")
			.value("N" , "For -weight, 0 to 65535. In -neighbors, the neighbor to the north.")
			.value("NE" , "The neighbor to the north east.")
			.value("E" , "The neighbor to the east.")
			.value("SE" , "The neighbor to the south east.")
			.value("S" , "The neighbor to the south.")
			.value("SW" , "The neighbor to the south west.")
			.value("NW" , "The neighbor to the north west.")
			.undo(ONE_STEP)
			.note("Each neighbor is own (this terrain), empty (no tile), any (anything), or another terrain's name. A brush filling an area picks, for each cell, a tile whose neighbors match.")
			.note("The corner rule: a corner neighbor is kept only where both edges beside it are own; otherwise it becomes any, with a warning. An any that matters lets a fill pick the tile anywhere, which is warned about too.")
			.note("A tile belongs to one terrain at most, and every tile of a terrain is the same size.")
			.example("-terrain Ground Grass -tile 1 -neighbors own own own own own own own own -tile 2 -neighbors empty any own own own own own any" ,
				"Makes a Grass terrain of a middle tile and a top edge tile; the top edge's top corners are any, by the corner rule.")
			.example("-terrain Ground Grass -tile-size 16 16 -terrain-color #40A040 -tile 1 -weight 3 -avoid-repeats" , "Makes a terrain whose tile 1 is picked three times as often as a tile of weight 1, and never beside itself.")
			.seeAlso("-remove-terrain" , "-add-tile" , "-export-tile-set");

		command("-remove-terrain")
			.undo(ONE_STEP)
			.example("-remove-terrain Ground Grass" , "Removes the Grass terrain.")
			.seeAlso("-terrain");

		command("-export-tile-set")
			.value("NAMESPACE/NAME" , "The set's ID: a namespace and a name joined by one slash, without colons, such as mine/grass.")
			.value("TEXT" , "The display name; quote it if it has spaces.")
			.value("N" , "A revision number, 0 or more.")
			.value("NAME" , "A file name without an extension or folders.")
			.undo("Writes files, which -undo doesn't remove. The set's export settings (ID, revision, folder) are kept for the next export and can't be undone.")
			.note("Writes NAME.ctst and its atlas image, and NAME.nvq if a tile has nonvisual data or tags. Games load the .ctst.")
			.example("-export-tile-set Ground -id mine/ground -folder out" , "Exports Ground to out\\ground.ctst with its atlas.")
			.example("-export-tile-set Ground -indexed" , "Exports again with the last settings, revision one higher, as palette indices.")
			.seeAlso("-terrain" , "-tile-group" , "-export");

	}

	private static void export() {

		command("-export")
			.value("NAME" , "A file name without an extension or folders.")
			.value("N" , "1 to 100.")
			.value("EXPORTER" , "An exporter script's path, or its name in program/scripts/exporters.")
			.undo("Writes files, which -undo doesn't remove; the project doesn't change.")
			.note("The image holds every artboard where the layout puts it, so -layout, -move-artboard and -move-animation decide where frames land. Hidden layers are left out unless -hidden-layers.")
			.note("Every file the export should write is checked afterwards, and the command fails naming any that weren't.")
			.note("Translucent pixels are written with their color multiplied by their alpha and their alpha squared. Opaque pixels are exact.")
			.example("-export -folder out -name hero -png" , "Writes out\\hero.png.")
			.example("-export -folder out -name hero -png -ctsa -nvq -palettes -hide-checker" , "Writes the image without the checkered background, each animation's .ctsa, the .nvq and the palettes.")
			.example("-show-palette Night -export -folder out -name hero_night -png" , "Writes the art in a variant palette's colors.")
			.seeAlso("-layout" , "-frame-time" , "-show-palette" , "-export-tile-set");

	}

}
