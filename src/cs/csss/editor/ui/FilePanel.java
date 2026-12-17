package cs.csss.editor.ui;

import static cs.csss.ui.utils.UIUtils.toByte;

import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;

import java.util.Iterator;
import java.util.concurrent.ExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

import org.lwjgl.system.MemoryStack;

import static sc.core.ui.SCUIConstants.*;

import cs.csss.editor.DebugDisabledException;
import cs.csss.editor.Editor;
import cs.csss.editor.event.DetachAllShapesEvent;
import cs.csss.editor.palette.ColorPalette;
import cs.csss.engine.CSSSException;
import cs.csss.engine.Engine;
import cs.csss.misc.graphics.memory.GPUMemoryViewer;
import cs.csss.project.ArtboardLayout;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.ui.utils.UIUtils;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCCheckBox;
import sc.core.ui.SCElements.SCUI.SCLayout.SCMenuBar;
import sc.core.ui.SCElements.SCUI.SCLayout.SCRadio;
import sc.core.ui.SCElements.SCUI.SCLayout.SCMenuBar.SCMenu;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCElements.SCUI.SCRow;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * File panel is the top bar panel. It contains some buttons and menus for doing things in Sprite Studio.
 */
public class FilePanel {
	
	/**
	 * Height of the file panel in pixels. It sits at the top of the window.
	 */
	public static final int HEIGHT = 70;
	
	private boolean showingCheckeredBackground = true;

	
	/**
	 * Creates a file panel.
	 * 
	 * @param editor the editor
	 * @param nuklear Nuklear factory
	 */
	public FilePanel(Editor editor , SCNuklear nuklear) {
		
		SCUserInterface ui = new SCUserInterface(nuklear , "Sprite Studio" , 0.001f , 0.001f , 0.999f , 0.0f);
		ui.positioner.height(HEIGHT);
		ui.flags |= UI_TITLED|UI_BORDERED|UI_UNSCROLLABLE;
		
		SCRow menuBarRow = ui.new SCRow(30);
		menuBarRow.pushWidth(60).pushWidth(60).pushWidth(60).pushWidth(60).pushWidth(60).pushWidth(60);
		SCMenuBar menuBar = menuBarRow.new SCMenuBar(); 
		 
		SCMenu 
			fileMenu = menuBar.new SCMenu(nuklear , "File" , 100 , 400),
			editMenu = menuBar.new SCMenu(nuklear , "Edit" , 200 , 400),
			viewMenu = menuBar.new SCMenu(nuklear , "View" , 230 , 200) ,
			projectMenu = menuBar.new SCMenu(nuklear , "Project" , 230 , 400),
			optionsMenu = menuBar.new SCMenu(nuklear , "Options" , 349 , 400) ,
			layoutMenu = menuBar.new SCMenu(nuklear , "Layout" , 349 , 400);
						
		SCDynamicRow saveButtonRow = fileMenu.new SCDynamicRow() ; saveButtonRow.new SCButton("Save" , editor::saveProject);
		SCDynamicRow saveAsButtonRow = fileMenu.new SCDynamicRow() ; saveAsButtonRow.new SCButton("Save As" , editor::startProjectSaveAs);
		fileMenu.new SCDynamicRow().new SCButton("Load" , editor::startLoadProject);
		
		SCDynamicRow exportButtonRow = fileMenu.new SCDynamicRow() ; exportButtonRow.new SCButton("Export" , editor::startExport);		
		fileMenu.new SCDynamicRow().new SCButton("Exit" , editor::exit);
		
		saveButtonRow.doLayout = () -> editor.project() != null;
		saveAsButtonRow.doLayout = () -> editor.project() != null;
		exportButtonRow.doLayout = () -> editor.project() != null;
		
		editMenu.new SCDynamicRow().new SCButton("Undo" , editor::undo);
		editMenu.new SCDynamicRow().new SCButton("Redo" , editor::redo);
		editMenu.new SCDynamicRow().new SCButton("Create New Script" , editor::startCreateNewScript);
		SCDynamicRow addTextRow = editMenu.new SCDynamicRow();
		addTextRow.new SCButton("Add Text" , editor::startTextMenu);
		addTextRow.doLayout = () -> editor.project() != null && !editor.paletteEditing();
		SCDynamicRow runArtboardScriptRow = editMenu.new SCDynamicRow();
		runArtboardScriptRow.new SCButton("Run Artboard Script" , editor::startRunArtboardScript);
		runArtboardScriptRow.doLayout = () -> !editor.paletteEditing();
		editMenu.new SCDynamicRow().new SCButton("Run Project Script" , editor::startRunProjectScript);
		
		SCDynamicRow detachAllShapesRow = editMenu.new SCDynamicRow();
		detachAllShapesRow.new SCButton("Detach All Shapes" , () -> editor.eventPush(new DetachAllShapesEvent(editor.project() , editor)));
		detachAllShapesRow.doLayout = () -> editor.project() != null;

		SCDynamicRow applyValueRow = editMenu.new SCDynamicRow();
		UIUtils.toolTip(
			applyValueRow.new SCButton("Apply Value To Art" , editor::startApplyNonVisualValue) ,
			"Gives every texel that has art, on every artboard, a nonvisual value: a starting point for hurtboxes and the like."
		);
		applyValueRow.doLayout = () -> editor.project() != null && !editor.paletteEditing();
		
		SCCheckBox colorInputTypeCheck = editMenu.new SCDynamicRow(20).new SCCheckBox(
			"Color Inputs Are Hex" , 
			editor::colorInputsAreHex , 
			editor::toggleColorInputsAreHex
		);
		
		UIUtils.toolTip(colorInputTypeCheck, "Determines whether color input dialogues will expect hexadecimal or decimal input formats.");
		editMenu.attachedLayout((context) -> {
			
			try(MemoryStack stack = MemoryStack.stackPush()) {
				
				Iterator<ColorPalette> palettes = ColorPalette.palettes();
				while(palettes.hasNext()) {
					
					ColorPalette next = palettes.next();
					nk_layout_row_dynamic(context , 20 , 1);
					if(nk_checkbox_text(context , "Show " + next.name , toByte(stack , next.show()))) next.toggleShow();
					
				}
			
			}
			
		});
				
		projectMenu.new SCDynamicRow().new SCButton("New Project" , editor::startNewProject);
		
		BooleanSupplier doLayoutProjectButtons = () -> editor.project() != null;
		//artboards, animations and layers can't be added while the palette editor shows only the palette
		BooleanSupplier doLayoutArtboardButtons = () -> editor.project() != null && !editor.paletteEditing();
		
		SCDynamicRow addArtboardRow = projectMenu.new SCDynamicRow() , 
			addAnimationRow = projectMenu.new SCDynamicRow() ,
			addVisualLayerRow = projectMenu.new SCDynamicRow() ,
			addNonVisualLayerRow = projectMenu.new SCDynamicRow();
		
		addArtboardRow.new SCButton("Add Artboard" , editor::startNewArtboard);
		addAnimationRow.new SCButton("Add Animation" , editor::startNewAnimation);
		addVisualLayerRow.new SCButton("Add Visual Layer" , editor::startNewVisualLayer);
		addNonVisualLayerRow.new SCButton("Add Layer Type" , editor::startNewLayerType);
		
		SCDynamicRow 
			toggleAnimationPanelRow = viewMenu.new SCDynamicRow(),
			toggleTileSetPanelRow = viewMenu.new SCDynamicRow(),
			toggleLevelTilesRow = viewMenu.new SCDynamicRow(),
			togglePaletteUIRow = viewMenu.new SCDynamicRow();
		//radios since only one of these panels can show. Clicking the one that is showing closes it
		toggleAnimationPanelRow.new SCRadio("Animation Panel" , editor::isAnimationPanelShowing , editor::toggleAnimationPanel);
		toggleTileSetPanelRow.new SCRadio("Tile Set Editor" , editor::isTileSetPanelShowing , editor::toggleTileSetPanel);
		toggleLevelTilesRow.new SCRadio("Level Tiles" , editor::isLevelTilesShowing , editor::toggleLevelTilesPanel);
		UIUtils.toolTip(
			togglePaletteUIRow.new SCCheckBox("Palette Editor" , editor::paletteEditing , editor::togglePaletteEditor) ,
			"Hides the artboards and shows the palette, to draw it and mark its subregions."
		);

		addAnimationRow.doLayout = doLayoutArtboardButtons;
		addVisualLayerRow.doLayout = doLayoutArtboardButtons;
		addNonVisualLayerRow.doLayout = doLayoutArtboardButtons;
		addArtboardRow.doLayout = doLayoutArtboardButtons;
		toggleAnimationPanelRow.doLayout = doLayoutArtboardButtons;
		toggleTileSetPanelRow.doLayout = doLayoutArtboardButtons;
		toggleLevelTilesRow.doLayout = doLayoutArtboardButtons;
		togglePaletteUIRow.doLayout = doLayoutProjectButtons; 
		
		optionsMenu.new SCDynamicRow().new SCButton("Toggle Fullscreen" , editor::toggleFullscreen);
		
		SCRow undoRedoSizeConfig = optionsMenu.new SCRow(30);
		undoRedoSizeConfig.pushWidth(190).pushWidth(100).pushWidth(40);
		
		undoRedoSizeConfig.new SCText(() -> "Undo/Redo Size (" + editor.undoCapacity() + ", " + editor.redoCapacity() + ")");
		SCTextEditor sizeInput = undoRedoSizeConfig.new SCTextEditor(4 , SCNuklear.DECIMAL_FILTER);
		undoRedoSizeConfig.new SCButton("Set" , () -> editor.setUndoAndRedoCapacity(Integer.parseInt(sizeInput.toString())));
		
		optionsMenu.new SCDynamicRow().new SCIntProperty(
			"Camera Move Rate" , 
			1 , 
			1 , 
			1 , 
			999 , 
			editor.setCameraMoveRate , 
			editor.getCameraMoveRate
		);
		
		SCDynamicRow optionsRow1 = optionsMenu.new SCDynamicRow();
		optionsRow1.new SCButton("Controls" , editor::startEditingControls);
		optionsRow1.new SCButton("Background" , editor::startCheckeredBackgroundSettings);
		
		optionsMenu.new SCDynamicRow().new SCButton("Simulation Framerate" , editor::startSetSimulationFrameRate);
		
		optionsMenu.new SCDynamicRow().new SCButton("Select UI Theme" , editor::startSelectUITheme);
		
		/*
		 * Layout menu: how animations and loose artboards are arranged
		 */
		
		
		
		
		UIUtils.toolTip(
			layoutMenu.new SCDynamicRow().new SCIntProperty(
				"Animation Gap" , 
				1 , 
				1 , 
				0 , 
				999 , 
				value -> changeLayout(editor , old -> new ArtboardLayout.Settings(value , old.looseHorizontalGap() , old.verticalGap() , old.mixLoose() , old.bigArtboardBelow())) ,
				() -> ArtboardLayout.settings().horizontalGap()
			) ,
			"Space between animations that share a row. The frames of an animation never have a gap."
		);
		
		UIUtils.toolTip(
			layoutMenu.new SCDynamicRow().new SCIntProperty(
				"Loose Artboard Gap" , 
				1 , 
				1 , 
				0 , 
				999 , 
				value -> changeLayout(editor , old -> new ArtboardLayout.Settings(old.horizontalGap() , value , old.verticalGap() , old.mixLoose() , old.bigArtboardBelow())) ,
				() -> ArtboardLayout.settings().looseHorizontalGap()
			) ,
			"Space before a loose artboard in a row."
		);
		
		UIUtils.toolTip(
			layoutMenu.new SCDynamicRow().new SCIntProperty(
				"Row Gap" , 
				1 , 
				1 , 
				0 , 
				999 , 
				value -> changeLayout(editor , old -> new ArtboardLayout.Settings(old.horizontalGap() , old.looseHorizontalGap() , value , old.mixLoose() , old.bigArtboardBelow())) ,
				() -> ArtboardLayout.settings().verticalGap()
			) ,
			"Vertical space between rows."
		);
		
		UIUtils.toolTip(
			layoutMenu.new SCDynamicRow(20).new SCCheckBox(
				"Mix Loose Artboards With Animations" , 
				() -> ArtboardLayout.settings().mixLoose() , 
				() -> changeLayout(editor , old -> new ArtboardLayout.Settings(old.horizontalGap() , old.looseHorizontalGap() , old.verticalGap() , !old.mixLoose() , old.bigArtboardBelow()))
			) ,
			"Lets loose artboards fill the room an animation row has left. Off keeps them in their own rows below the animations."
		);
		
		SCDynamicRow bigOnTopRow = layoutMenu.new SCDynamicRow(20) , bigBelowRow = layoutMenu.new SCDynamicRow(20);
		SCRadio bigOnTop = bigOnTopRow.new SCRadio(
			"Wide Artboard Is The Top Row" , 
			() -> !ArtboardLayout.settings().bigArtboardBelow() , 
			() -> changeLayout(editor , old -> new ArtboardLayout.Settings(old.horizontalGap() , old.looseHorizontalGap() , old.verticalGap() , old.mixLoose() , false))
		);
		SCRadio bigBelow = bigBelowRow.new SCRadio(
			"Wide Artboard Below The Animations" , 
			() -> ArtboardLayout.settings().bigArtboardBelow() , 
			() -> changeLayout(editor , old -> new ArtboardLayout.Settings(old.horizontalGap() , old.looseHorizontalGap() , old.verticalGap() , old.mixLoose() , true))
		);
		SCRadio.groupAll(bigOnTop , bigBelow);
		UIUtils.toolTip(bigOnTop , "A single artboard wider than every animation is the top row, and the widest any row can be.");
		UIUtils.toolTip(bigBelow , "A single artboard wider than every animation goes under the last row that has an animation.");
		
		/*
		 * Steam workshop Menu
		 */
		
		if(editor.isSteamInitialized()) {
			
			 SCMenu steamMenu = menuBar.new SCMenu(nuklear , "Steam" , 349 , 400);
			 steamMenu.new SCDynamicRow().new SCButton("Post to Workshop" , editor::startSteamWorkshopItemUpload);
			 steamMenu.new SCDynamicRow().new SCButton("Update Workshop Item" , editor::startSteamWorkshopItemUpdate);
			
		}
		
		if(Engine.isDebug()) {
			
			menuBarRow.pushWidth(60);
			SCMenu debugMenu = menuBar.new SCMenu(nuklear , "Debug" , 349 , 400);
			
			debugMenu.new SCDynamicRow().new SCButton("Toggle Realtime Mode" , () -> {
				
				try {
					
					editor.toggleRealtime();
					
				} catch (DebugDisabledException e) {
					
					e.printStackTrace();
					
				}
				
			});
			
			SCDynamicRow paletteRow1 = debugMenu.new SCDynamicRow(20);
			SCDynamicRow paletteRow2 = debugMenu.new SCDynamicRow(20);
			paletteRow1.doLayout = () -> editor.project() != null;
			paletteRow2.doLayout = paletteRow1.doLayout;
			paletteRow1.new SCText(() -> {
				
				return "Palette Size: " + editor.project().visualPalette().width() + ", " + editor.project().visualPalette().height();
				
			});
			
			paletteRow2.new SCText(() -> {
				
				return 
					"Next Free Cell: " + 
					editor.project().visualPalette().currentCol() + 
					", " + 
					editor.project().visualPalette().currentRow();
			});
			
			SCDynamicRow undoRedoStatsRow = debugMenu.new SCDynamicRow(20);
			undoRedoStatsRow.new SCText(() -> "Undo Size: " + editor.undoSize());
			undoRedoStatsRow.new SCText(() -> "Redo Size: " + editor.redoSize());
			
			int conversion = 1024 * 1024;
			SCDynamicRow memoryRow1 = debugMenu.new SCDynamicRow(20);
			memoryRow1.new SCText(() -> String.format(
				"Heap Size: %d, Available: %d" ,
				Runtime.getRuntime().totalMemory() / conversion , 
				Runtime.getRuntime().freeMemory() / conversion
			));
			
			SCDynamicRow memoryRow2 = debugMenu.new SCDynamicRow(20);
			memoryRow2.new SCText(() -> getGPUResourceString(editor));
			
			debugMenu.new SCDynamicRow().new SCButton("Toggle Transparent Background" , () -> {
				
				showingCheckeredBackground = !showingCheckeredBackground;
				editor.rendererPost(() -> {
					
					if(!showingCheckeredBackground) editor.project().forEachPalette(ArtboardPalette::hideCheckeredBackground);
					else editor.project().forEachPalette(ArtboardPalette::showCheckeredBackground);
					
				});
				
			});
			
			debugMenu.new SCDynamicRow().new SCButton("Switch Shader" , () -> {
				
				CSSSProject.setTheCurrentShader(CSSSProject.theTextureShader());
				
			});
			
			debugMenu.new SCDynamicRow().new SCButton("Throw Exception" , () -> {
				
				throw new CSSSException(new RuntimeException());
				
			});
			
			debugMenu.new SCDynamicRow().new SCButton("Open Styler" , () -> {
				
				editor.startUICustomizer();
				
			});

			//these were in the LHS before it became the color panel and brush strip
			SCDynamicRow debugProjectRow = debugMenu.new SCDynamicRow();
			debugProjectRow.new SCButton("Add Debug Project" , () -> {

				try {

					editor.requestDebugProject();

				} catch (DebugDisabledException e) {

					throw new IllegalStateException(e);

				}

			});

			debugProjectRow.doLayout = () -> editor.project() == null;

			debugMenu.new SCDynamicRow().new SCButton("Arrange Animations" , () -> {

				CSSSProject project = editor.project();
				if(project != null) project.arrangeArtboards();

			});
		
			debugMenu.new SCDynamicRow().new SCButton(
				"Dump Current Palette" , 
				() -> editor.rendererPost(() -> editor.project().currentPalette().dumpToFile())
			);
		
			debugMenu.new SCDynamicRow().new SCButton("Hide Shapes And Lines" , () -> editor.rendererPost(() -> editor.project().currentArtboard().withdrawAllObjects()));
			
		}
		
	}
	
	/**
	 * Applies new layout settings and arranges the artboards again.
	 */
	private static void changeLayout(Editor editor , UnaryOperator<ArtboardLayout.Settings> change) {
		
		ArtboardLayout.Settings old = ArtboardLayout.settings();
		ArtboardLayout.settings(change.apply(old));
		if(ArtboardLayout.settings().equals(old)) return;
		
		CSSSProject project = editor.project();
		if(project != null) project.arrangeArtboards();
		
	}
	
	private String getGPUResourceString(Editor editor) {
		
		try {
			
			return String.format(
				"VRAM: %d, Remaining: %d", 
				editor.rendererMake(GPUMemoryViewer::getTotalAvailableVRAM).get() , 
				editor.rendererMake(GPUMemoryViewer::getCurrentAvailableVRAM).get()
			);
			
		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();
			return null;
			
		}		
		
	}
	
}