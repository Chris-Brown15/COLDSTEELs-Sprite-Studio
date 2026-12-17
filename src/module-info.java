/**
 * 
 */
/**
 * 
 */
module CS_Sprite_Studio {
	
	requires transitive org.lwjgl;
	requires transitive steel.Module;
	requires org.joml;
	requires org.lwjgl.opengl;
	requires transitive steamworks4j;
	requires java.desktop;
	requires org.lwjgl.lz4;
	requires java.sql;
	requires org.python.jython2.standalone;
	requires transitive net.steelsoftworks.nvq;
	requires transitive net.steelsoftworks.tiles;
	exports cs.csss.editor;
	exports cs.csss.editor.event;
	exports cs.csss.editor.brush;
	exports cs.csss.editor.line;
	exports cs.csss.editor.shape;
	exports cs.csss.editor.ui;
	exports cs.csss.editor.palette;
	exports cs.csss.project;
	//not exported: nonvisual data follows the NVQ specification, and scripts, which reach exported packages, aren't given ways to edit it
	//scripts use Artboards and RegionIterator, and Jython can only call public members of exported packages
	exports cs.csss.project.utils;
	exports cs.csss.engine;
	exports cs.ext.steamworks;
	exports cs.csss.misc.files;
	exports cs.csss.ui.menus;
	exports cs.csss.utils;
	exports cs.csss.project.io;
	exports cs.bringover.cs.core.utils.data;
	exports cs.csss.steamworks;
	
	
}