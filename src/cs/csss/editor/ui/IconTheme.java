package cs.csss.editor.ui;

import cs.csss.engine.UITheme;
import cs.csss.misc.ui.CTSS;

/**
 * The themes that have their own set of icons in {@code assets/icons/}. Each set is a folder named by {@link #folder}. A theme that isn't
 * listed here, such as one a user made, uses {@link #DEFAULT}, the icons made for Nuklear's default style.
 */
public enum IconTheme {

	DEFAULT("default" , null) ,
	DARK_V2("dark-theme-v2" , "Dark Theme v2") ,
	LIGHT_V2("light-theme-v2" , "Light Theme v2") ,
	LIGHT("light-theme" , "Light Theme") ,
	BASIC_DARK("basic-dark" , "basic-dark") ,
	BUBBLEGUM("bubblegum" , "bubblegum") ,
	EMBER("ember" , "ember") ,
	NEON("neon" , "neon") ,
	PAPER("paper" , "paper") ,
	PIXEL_TOOL("pixel-tool" , "pixel-tool") ,
	SLATE("slate" , "slate");

	private static final IconTheme[] VALUES = values();

	/**
	 * Name of the folder in {@code assets/icons/} holding this set's icons.
	 */
	public final String folder;

	//name of the theme's file in assets/themes/, without its extension
	private final String themeName;

	IconTheme(String folder , String themeName) {

		this.folder = folder;
		this.themeName = themeName;

	}

	/**
	 * Returns the icon set for {@code theme}, or {@link #DEFAULT} if it has none of its own.
	 *
	 * @param theme {@code @Nullable} the current theme; {@code null} is Nuklear's default style
	 * @return The icon set to use.
	 */
	public static IconTheme forTheme(UITheme theme) {

		if(theme == null || theme.name() == null) return DEFAULT;

		String name = theme.name().replace('\\' , '/');
		name = name.substring(name.lastIndexOf('/') + 1);
		if(name.endsWith(CTSS.ending)) name = name.substring(0 , name.length() - CTSS.ending.length());

		for(IconTheme x : VALUES) if(x.themeName != null && x.themeName.equalsIgnoreCase(name)) return x;
		return DEFAULT;

	}

}
