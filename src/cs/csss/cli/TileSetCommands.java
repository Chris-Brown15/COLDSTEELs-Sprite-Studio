package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import cs.csss.editor.event.AddTileEvent;
import cs.csss.editor.event.CreateTileSetEvent;
import cs.csss.editor.event.DeleteTileSetEvent;
import cs.csss.editor.event.RemoveTileEvent;
import cs.csss.editor.event.RenameTileSetEvent;
import cs.csss.editor.event.TileSetChangeEvent;
import cs.csss.misc.files.CSFolder;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;
import cs.csss.project.io.TileSetExporter;
import cs.csss.ui.menus.ExportTileSetMenu;
import net.ss.tiles.Direction;
import net.ss.tiles.Terrain;
import net.ss.tiles.TileGroup;

/**
 * Commands that author tile sets from artboards, as the app's Tile Set Editor does: sets, tiles with permanent IDs, picker groups,
 * terrains, and exporting a set as a {@code .ctst} file with its atlas. Building levels from loaded sets isn't available, since it is
 * painting with the Tiles brush.
 */
final class TileSetCommands {

	private static final String AREA = "Tile sets";

	//the terrain editor's colors for new terrains, in turn
	private static final int[] TERRAIN_COLORS = {0x4CAF50FF , 0x2196F3FF , 0xFF9800FF , 0x9C27B0FF , 0xF44336FF , 0x795548FF , 0x00BCD4FF , 0xCDDC39FF};

	private static final String DIRECTIONS = "N NE E SE S SW W NW";

	private TileSetCommands() {}

	static void register() {

		CliCommands.add(AREA , "-new-tile-set" , "NAME" , "Makes a new, empty tile set.")
			.run((context , invocation) -> {

				CSSSProject project = context.project();
				String name = invocation.value(0);
				if(name.isBlank()) throw new CliUsageException("a tile set's name can't be blank.");
				if(!project.canNameTileSet(null , name)) throw new CliException("a tile set is already named " + quote(name) + ".");
				context.push(new CreateTileSetEvent(project , name));
				return "made " + quote(name);

			});

		CliCommands.add(AREA , "-rename-tile-set" , "NAME NEW_NAME" , "Renames a tile set.")
			.run((context , invocation) -> {

				CSSSProject project = context.project();
				TileSet set = set(context , invocation.value(0));
				String name = invocation.value(1);
				if(name.equals(set.name())) return quote(name) + " already has that name";
				if(name.isBlank()) throw new CliUsageException("a tile set's name can't be blank.");
				if(!project.canNameTileSet(set , name)) throw new CliException("another tile set is already named " + quote(name) + ".");
				context.push(new RenameTileSetEvent(project , set , name));
				return "renamed " + quote(invocation.value(0)) + " to " + quote(name);

			});

		CliCommands.add(AREA , "-delete-tile-set" , "NAME" , "Deletes a tile set; its artboards stay.")
			.run((context , invocation) -> {

				TileSet set = set(context , invocation.value(0));
				context.push(new DeleteTileSetEvent(context.project() , set));
				return "deleted " + quote(set.name());

			});

		CliCommands.add(AREA , "-add-tile" , "SET ARTBOARD" , "Adds an artboard to a tile set as a tile, which gets the set's next permanent ID.")
			.details("Every tile's width and height must be whole multiples of the smallest tile's, which is the set's cell size.")
			.run(TileSetCommands::addTile);

		CliCommands.add(AREA , "-remove-tile" , "SET ID" , "Removes a tile from a set, and from its groups and terrains. Its ID isn't used again.")
			.run((context , invocation) -> {

				TileSet set = set(context , invocation.value(0));
				EnvironmentTile tile = tile(set , invocation.value(1));
				context.push(new RemoveTileEvent(set , tile));
				return "removed tile " + tile.id() + " (" + quote(tile.name()) + ") from " + quote(set.name());

			});

		CliCommands.add(AREA , "-tile-group" , "SET NAME" , "Makes or replaces a picker group: tiles placed on a grid of cells the way they fit together.")
			.option("-columns" , "N" , "The grid's width in cells. Required.")
			.option("-rows" , "N" , "The grid's height in cells. Required.")
			.repeatable("-entry" , "ID COLUMN ROW" , "Places a tile with its top left at a cell, counted from the grid's top left.")
			.run(TileSetCommands::tileGroup);

		CliCommands.add(AREA , "-rename-tile-group" , "SET NAME NEW_NAME" , "Renames a picker group, keeping its tiles and layout.")
			.run((context , invocation) -> {

				TileSet set = set(context , invocation.value(0));
				int index = groupIndex(set , invocation.value(1));
				TileGroup group = set.groups().get(index);
				String name = invocation.value(2);
				if(name.equals(group.name())) return quote(name) + " already has that name";
				if(name.isBlank()) throw new CliUsageException("a group's name can't be blank.");
				for(TileGroup x : set.groups()) if(x != group && x.name().equals(name)) throw new CliException(quote(set.name()) + " already has a group named " + quote(name) + ".");

				//as the Tile Set Editor's Rename Group does
				List<TileGroup> groups = new ArrayList<>(set.groups());
				groups.set(index , new TileGroup(name , group.columns() , group.rows() , group.entries()));
				context.push(new TileSetChangeEvent(set , groups , set.terrains()));
				return "renamed " + quote(group.name()) + " in " + quote(set.name()) + " to " + quote(name);

			});

		CliCommands.add(AREA , "-remove-tile-group" , "SET NAME" , "Removes a picker group; its tiles stay in the set.")
			.run((context , invocation) -> {

				TileSet set = set(context , invocation.value(0));
				List<TileGroup> groups = new ArrayList<>(set.groups());
				groups.remove(groupIndex(set , invocation.value(1)));
				context.push(new TileSetChangeEvent(set , groups , set.terrains()));
				return "removed " + quote(invocation.value(1));

			});

		CliCommands.add(AREA , "-terrain" , "SET NAME" , "Makes or replaces a terrain: tiles of one size a brush picks between by their neighbors.")
			.option("-terrain-color" , "COLOR" , "The terrain's color, as #RRGGBBAA or #RRGGBB.")
			.option("-tile-size" , "W H" , "The size of the terrain's tiles; by default its own, or its first tile's.")
			.block("-tile" , "ID" , "Puts a tile in the terrain; the options after it describe it.")
			.blockOption("-weight" , "N" , "How often a brush picks it among tiles that fit; 0 means placed by hand only; 1 by default.")
			.blockOption("-avoid-repeats" , "" , "The brush avoids putting it beside itself.")
			.blockOption("-neighbors" , DIRECTIONS , "What it expects around it: own, empty, any, or another terrain's name; own by default.")
			.details(
				"A terrain given again is replaced, keeping its ID. A tile belongs to one terrain at most. A corner is only kept while both edges " +
				"beside it are own; otherwise it becomes any, as in the terrain editor. An any the matcher counts lets a fill pick the tile " +
				"anywhere, so it is warned about."
			)
			.run(TileSetCommands::terrain);

		CliCommands.add(AREA , "-remove-terrain" , "SET NAME" , "Removes a terrain; other tiles that expected it expect any instead.")
			.run(TileSetCommands::removeTerrain);

		CliCommands.add(AREA , "-export-tile-set" , "SET" , "Exports a tile set as a .ctst file, with its atlas, and a .nvq file if its tiles have nonvisual data.")
			.option("-id" , "NAMESPACE/NAME" , "The set ID; by default the last export's, or mine/ and the set's name.")
			.option("-display-name" , "TEXT" , "The name shown to users; the set's name by default.")
			.option("-revision" , "N" , "The revision; one more than the last export's by default.")
			.option("-folder" , "FOLDER" , "Where the files go, made if missing; the last export's folder, or exports, by default.")
			.option("-file" , "NAME" , "The file name, without an extension; the set's name by default.")
			.option("-indexed" , "" , "Writes the atlas as palette indices plus a palette image.")
			.option("-colors" , "" , "Writes the atlas as colors. Without -indexed or -colors, the last export's choice is kept.")
			.run(TileSetCommands::export);

	}

	private static String addTile(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		TileSet set = set(context , invocation.value(0));
		Artboard artboard = project.levelArtboard(context.artboard(invocation.value(1)));
		if(set.contains(artboard)) throw new CliException(quote(artboard.name) + " is already a tile of " + quote(set.name()) + ".");
		if(!set.acceptsSize(artboard.width() , artboard.height())) throw new CliException(String.format(
			"%s is %d x %d, which breaks %s's size rule: every tile must be a whole multiple of the smallest, %d x %d." ,
			quote(artboard.name) ,
			artboard.width() ,
			artboard.height() ,
			quote(set.name()) ,
			set.cellWidth() ,
			set.cellHeight()
		));

		AddTileEvent event = new AddTileEvent(set , artboard);
		context.push(event);
		return "added " + quote(artboard.name) + " to " + quote(set.name()) + " as tile " + event.tileId();

	}

	private static String tileGroup(CliContext context , Invocation invocation) {

		TileSet set = set(context , invocation.value(0));
		String name = invocation.value(1);
		if(name.isBlank()) throw new CliUsageException("a group's name can't be blank.");
		if(!invocation.has("-columns") || !invocation.has("-rows")) throw new CliUsageException("give -columns N and -rows N, the grid's size.");
		int columns = invocation.optionInteger("-columns" , 1 , 4096 , 1) , rows = invocation.optionInteger("-rows" , 1 , 4096 , 1);
		if(set.cellWidth() == 0) throw new CliException(quote(set.name()) + " has no tiles yet.");

		//a tile covers as many cells as it is multiples of the cell size
		boolean[][] taken = new boolean[rows][columns];
		List<TileGroup.Entry> entries = new ArrayList<>();
		for(List<String> x : invocation.occurrences("-entry")) {

			EnvironmentTile tile = tile(set , x.get(0));
			int column = Switches.integer(x.get(1) , "-entry's COLUMN" , 0 , columns - 1) , row = Switches.integer(x.get(2) , "-entry's ROW" , 0 , rows - 1);
			int wide = tile.width() / set.cellWidth() , tall = tile.height() / set.cellHeight();
			if(column + wide > columns || row + tall > rows) throw new CliException("tile " + tile.id() + " at " + column + " " + row + " runs off the " + columns + " x " + rows + " grid.");
			for(int r = row ; r < row + tall ; r++) for(int c = column ; c < column + wide ; c++) {

				if(taken[r][c]) throw new CliException("tile " + tile.id() + " at " + column + " " + row + " overlaps another tile of the group.");
				taken[r][c] = true;

			}

			entries.add(new TileGroup.Entry(tile.id() , column , row));

		}

		//entries are kept in increasing (row , column) order
		entries.sort(Comparator.comparingInt(TileGroup.Entry::row).thenComparingInt(TileGroup.Entry::column));
		TileGroup group = new TileGroup(name , columns , rows , entries);
		List<TileGroup> groups = new ArrayList<>(set.groups());
		int existing = -1;
		for(int i = 0 ; i < groups.size() ; i++) if(groups.get(i).name().equals(name)) existing = i;
		if(existing >= 0) groups.set(existing , group);
		else groups.add(group);

		context.push(new TileSetChangeEvent(set , groups , set.terrains()));
		return (existing >= 0 ? "replaced " : "made ") + quote(name) + " in " + quote(set.name()) + " with " + entries.size() + (entries.size() == 1 ? " tile" : " tiles");

	}

	private static String terrain(CliContext context , Invocation invocation) {

		TileSet set = set(context , invocation.value(0));
		String name = invocation.value(1);
		if(name.isBlank()) throw new CliUsageException("a terrain's name can't be blank.");

		List<Terrain> terrains = new ArrayList<>(set.terrains());
		Terrain existing = null;
		for(Terrain x : terrains) if(x.name().equals(name)) existing = x;

		int id = existing != null ? existing.id() : 1;
		if(existing == null) for(Terrain x : terrains) id = Math.max(id , x.id() + 1);

		int width , height;
		if(invocation.has("-tile-size")) {

			width = Switches.integer(invocation.optionValues("-tile-size").get(0) , "-tile-size's W" , 1 , 100_000);
			height = Switches.integer(invocation.optionValues("-tile-size").get(1) , "-tile-size's H" , 1 , 100_000);

		} else if(existing != null) {

			width = existing.tileWidth();
			height = existing.tileHeight();

		} else if(!invocation.blocks().isEmpty()) {

			EnvironmentTile first = tile(set , invocation.blocks().get(0).value(0));
			width = first.width();
			height = first.height();

		} else throw new CliUsageException("give -tile-size W H or at least one -tile, so the terrain's tile size is known.");

		int color = existing != null ? existing.color() : TERRAIN_COLORS[terrains.size() % TERRAIN_COLORS.length];
		if(invocation.has("-terrain-color")) {

			byte[] given = Switches.color(invocation.option("-terrain-color") , "-terrain-color" , 4);
			color = (given[0] & 0xff) << 24 | (given[1] & 0xff) << 16 | (given[2] & 0xff) << 8 | given[3] & 0xff;

		}

		List<Terrain.TerrainTile> tiles = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		for(Switches block : invocation.blocks()) tiles.add(terrainTile(set , terrains , existing , block , id , width , height , name , tiles , warnings));
		tiles.sort(Comparator.comparingInt(Terrain.TerrainTile::tileId));

		Terrain terrain = new Terrain(id , name , color , width , height , tiles);
		if(existing != null) terrains.set(terrains.indexOf(existing) , terrain);
		else terrains.add(terrain);

		for(String x : warnings) context.warn(x);
		context.push(new TileSetChangeEvent(set , set.groups() , terrains));
		return (existing != null ? "replaced " : "made ") + quote(name) + " in " + quote(set.name()) + " with " + tiles.size() + (tiles.size() == 1 ? " tile" : " tiles");

	}

	private static Terrain.TerrainTile terrainTile(
		TileSet set ,
		List<Terrain> terrains ,
		Terrain replacing ,
		Switches block ,
		int own ,
		int width ,
		int height ,
		String terrainName ,
		List<Terrain.TerrainTile> earlier ,
		List<String> warnings
	) {

		EnvironmentTile tile = tile(set , block.value(0));
		if(tile.width() != width || tile.height() != height) {

			throw new CliException("tile " + tile.id() + " is " + tile.width() + " x " + tile.height() + ", but " + quote(terrainName) + "'s tiles are " + width + " x " + height + ".");

		}

		for(Terrain.TerrainTile x : earlier) if(x.tileId() == tile.id()) throw new CliUsageException("tile " + tile.id() + " is given twice.");
		//a tile belongs to one terrain at most (CTST spec §3.7)
		for(Terrain x : terrains) if(x != replacing) for(Terrain.TerrainTile y : x.tiles()) if(y.tileId() == tile.id()) {

			throw new CliException("tile " + tile.id() + " is already in the terrain " + quote(x.name()) + ".");

		}

		int weight = block.optionInteger("-weight" , 0 , 0xFFFF , 1);
		int flags = block.has("-avoid-repeats") ? Terrain.AVOID_REPEATS : 0;
		int[] neighbors = new int[8];
		List<String> given = block.optionValues("-neighbors");
		for(int d = 0 ; d < 8 ; d++) neighbors[d] = given == null ? own : neighbor(terrains , replacing , given.get(d) , own , width , height);

		//a corner may expect something only while both edges beside it are the terrain's own, as the terrain editor keeps it
		boolean[] reset = new boolean[8];
		for(int d = 1 ; d < 8 ; d += 2) {

			Direction corner = Direction.of(d);
			if(neighbors[corner.edgeBefore().ordinal()] != own || neighbors[corner.edgeAfter().ordinal()] != own) {

				if(neighbors[d] != Terrain.ANY) reset[d] = true;
				neighbors[d] = Terrain.ANY;

			}

		}

		String[] names = DIRECTIONS.split(" ");
		StringBuilder resetNames = new StringBuilder();
		for(int d = 1 ; d < 8 ; d += 2) if(reset[d] && given != null && !given.get(d).equalsIgnoreCase("any")) resetNames.append(resetNames.isEmpty() ? "" : ", ").append(names[d]);
		if(!resetNames.isEmpty()) warnings.add("tile " + tile.id() + "'s corners " + resetNames + " became any, since the edges beside them aren't own.");

		//any matches the terrain too, so a counted any lets fills pick the tile anywhere (the any trap)
		StringBuilder counted = new StringBuilder();
		for(int d = 0 ; d < 8 ; d++) {

			boolean corner = (d & 1) == 1;
			boolean matters = !corner || neighbors[Direction.of(d).edgeBefore().ordinal()] == own && neighbors[Direction.of(d).edgeAfter().ordinal()] == own;
			if(matters && neighbors[d] == Terrain.ANY) counted.append(counted.isEmpty() ? "" : ", ").append(names[d]);

		}

		if(!counted.isEmpty() && weight > 0) warnings.add("tile " + tile.id() + " expects any at " + counted + ", so fills may pick it anywhere. Use empty for \"not this terrain\".");
		return new Terrain.TerrainTile(tile.id() , weight , flags , neighbors);

	}

	private static int neighbor(List<Terrain> terrains , Terrain replacing , String text , int own , int width , int height) {

		switch(text.toLowerCase(Locale.ROOT)) {

			case "own": return own;
			case "empty": return Terrain.EMPTY;
			case "any": return Terrain.ANY;
			default: break;

		}

		//another terrain of the same size, as the terrain editor offers
		for(Terrain x : terrains) if(x != replacing && x.name().equals(text)) {

			if(x.tileWidth() != width || x.tileHeight() != height) throw new CliException("the terrain " + quote(text) + "'s tiles aren't this terrain's size.");
			return x.id();

		}

		throw new CliUsageException("a neighbor must be own, empty, any or another terrain's name, not \"" + text + "\".");

	}

	private static String removeTerrain(CliContext context , Invocation invocation) {

		TileSet set = set(context , invocation.value(0));
		Terrain removed = null;
		for(Terrain x : set.terrains()) if(x.name().equals(invocation.value(1))) removed = x;
		if(removed == null) throw new CliException(quote(set.name()) + " has no terrain named " + quote(invocation.value(1)) + ".");

		//other terrains' tiles stop expecting it, as the terrain editor's Delete does
		List<Terrain> terrains = new ArrayList<>();
		for(Terrain x : set.terrains()) if(x != removed) {

			List<Terrain.TerrainTile> tiles = new ArrayList<>();
			for(Terrain.TerrainTile tile : x.tiles()) {

				int[] neighbors = new int[8];
				for(int d = 0 ; d < 8 ; d++) neighbors[d] = tile.neighbor(d) == removed.id() ? Terrain.ANY : tile.neighbor(d);
				for(int d = 1 ; d < 8 ; d += 2) {

					Direction corner = Direction.of(d);
					if(neighbors[corner.edgeBefore().ordinal()] != x.id() || neighbors[corner.edgeAfter().ordinal()] != x.id()) neighbors[d] = Terrain.ANY;

				}

				tiles.add(new Terrain.TerrainTile(tile.tileId() , tile.weight() , tile.flags() , neighbors));

			}

			terrains.add(new Terrain(x.id() , x.name() , x.color() , x.tileWidth() , x.tileHeight() , tiles));

		}

		context.push(new TileSetChangeEvent(set , set.groups() , terrains));
		return "removed " + quote(removed.name()) + " from " + quote(set.name());

	}

	private static String export(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		TileSet set = set(context , invocation.value(0));
		if(set.numberTiles() == 0) throw new CliException(quote(set.name()) + " has no tiles to export.");

		//the export dialogue's defaults: the last export's settings, with the revision raised
		String simpleName = set.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+" , "_");
		String id = invocation.option("-id" , set.exportSetId().isEmpty() ? "mine/" + simpleName : set.exportSetId()).strip();
		String displayName = invocation.option("-display-name" , set.name()).strip();
		String file = invocation.option("-file" , simpleName).strip();
		long revision = invocation.has("-revision") ? parseRevision(invocation.option("-revision")) : set.exportRevision() + 1;
		if(invocation.has("-indexed") && invocation.has("-colors")) throw new CliUsageException("give -indexed or -colors, not both.");
		boolean indexed = invocation.has("-indexed") || (!invocation.has("-colors") && set.exportIndexed());

		int slash = id.indexOf('/');
		if(slash <= 0 || slash == id.length() - 1 || id.indexOf('/' , slash + 1) >= 0 || id.contains(":")) {

			throw new CliUsageException("the set ID must be a namespace and a name joined by one slash, without colons, such as mine/grass.");

		}

		if(displayName.isEmpty() || file.isEmpty() || file.matches(".*[\\\\/:*?\"<>|].*")) {

			throw new CliUsageException("give a display name, and a file name without \\ / : * ? \" < > |.");

		}

		String folderText = invocation.option("-folder");
		Path folder = folderText != null ? context.path(folderText) : Path.of(set.exportFolder().isEmpty() ? CSFolder.getRoot("exports").getRealPath() : set.exportFolder());
		try {

			Files.createDirectories(folder);

		} catch(IOException e) {

			throw new CliException("the folder " + folder + " couldn't be made: " + e.getMessage() , e);

		}

		ExportTileSetMenu.Choices choices = new ExportTileSetMenu.Choices(id , displayName , revision , folder.toString() , file , indexed);
		TileSetExporter exporter = new TileSetExporter(project , set , choices);
		List<String> written;
		try {

			//the art is read from the artboards on the render thread
			context.render(exporter::gather);
			written = exporter.write();

		} catch(Exception e) {

			Throwable cause = e.getCause() != null ? e.getCause() : e;
			throw new CliException(quote(set.name()) + " couldn't be exported: " + cause.getMessage() , e);

		}

		set.exported(id , folder.toString() , revision , indexed);
		return "exported " + quote(set.name()) + " as " + id + " revision " + revision + ": " + String.join(", " , written);

	}

	private static long parseRevision(String text) {

		try {

			long revision = Long.parseLong(text.strip());
			if(revision < 0) throw new NumberFormatException();
			return revision;

		} catch(NumberFormatException e) {

			throw new CliUsageException("-revision must be a whole number of 0 or more, not \"" + text + "\".");

		}

	}

	/**
	 * Returns the tile set named {@code name}.
	 *
	 * @param context the session
	 * @param name a tile set's name
	 * @return The set.
	 * @throws CliException if no tile set has that name.
	 */
	static TileSet set(CliContext context , String name) {

		for(TileSet x : context.project().getTileSets()) if(x.name().equals(name)) return x;
		throw CliContext.notFound("no tile set is named " + quote(name) , name , context.project().getTileSets().stream().map(TileSet::name).toList());

	}

	/*
	 * Returns the index of the set's picker group of the given name, or throws, suggesting a near name.
	 */
	private static int groupIndex(TileSet set , String name) {

		List<TileGroup> groups = set.groups();
		for(int i = 0 ; i < groups.size() ; i++) if(groups.get(i).name().equals(name)) return i;
		throw CliContext.notFound(quote(set.name()) + " has no group named " + quote(name) , name , groups.stream().map(TileGroup::name).toList());

	}

	private static EnvironmentTile tile(TileSet set , String id) {

		EnvironmentTile tile = set.tileById(Switches.integer(id , "ID" , 0 , Integer.MAX_VALUE));
		if(tile == null) throw new CliException(quote(set.name()) + " has no tile " + id + ".");
		return tile;

	}

}
