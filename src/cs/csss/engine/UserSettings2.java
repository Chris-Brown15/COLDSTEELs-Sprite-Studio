package cs.csss.engine;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import cs.csss.editor.Editor;
import cs.csss.editor.RegionLayerMode;
import cs.csss.editor.RotationStep;
import cs.csss.editor.SelectionShape;
import cs.csss.misc.files.CSFile;
import cs.csss.misc.files.CSFolder;
import cs.csss.misc.textio.CSTextIO;
import cs.csss.project.ArtboardLayout;
import cs.csss.project.CSSSProject;
import cs.csss.project.IndexTexture;
import cs.csss.project.io.CTSP2File;
import cs.csss.project.io.CTSP3File;
import cs.csss.project.io.CTSPFile;

/**
 * Class responsible for storing and retrieving user settings. This class is made for the purpose of scalability. It offers a single place to add and 
 * remove user settings.
 */
class UserSettings2 {

	private static final String fileName = "user settings2";

	/**
	 * Maps names of controls in older settings files to their current names. The old brush size controls had swapped names, so the
	 * old "Increase Brush Size" key actually shrank the brush. The Select Area brush replaced the region brushes and keeps the Move
	 * Region brush's key.
	 */
	private static final Map<String , String> RENAMED_CONTROLS = Map.of(
		"Increase Brush Size" , "Brush Size Down" ,
		"Decrease Brush Size" , "Brush Size Up" ,
		"Move Region Brush Hotkey" , "Select Area Brush Hotkey"
	);
	private static final CSFolder directory = CSFolder.getRoot("program");

	private static final String
		targetFPS 		= "TargetFPS",
		BGWidth 		= "BGWidth" , 
		BGHeight 		= "BGHeight", 
		stackSize 		= "StackSize", 
		wasFullScreen 	= "WasFullScreen" ,
		previousProject = "PreviousProject" ,
		windowWidth 	= "WindowWidth", 
		windowHeight 	= "WindowHeight", 
		windowX 		= "WindowX",
		windowY 		= "WindowY",
		cameraX 		= "CameraX",
		cameraY 		= "CameraY" ,
		cameraZoom		= "CameraZoom" ,
		currentTheme	= "Theme" ,
		regionLayerMode = "RegionLayerMode" ,
		selectionShape = "SelectionShape" ,
		rotationStep = "RotationStep" ,
		layoutHorizontalGap = "LayoutHGap" ,
		layoutLooseHorizontalGap = "LayoutLooseHGap" ,
		layoutVerticalGap = "LayoutVGap" ,
		layoutMixLoose = "LayoutMixLoose" ,
		layoutBigArtboardBelow = "LayoutBigBelow";
	
	
	UserSettings2() {}

	/**
	 * Writes the user setting file by binding the current state of all user setting fields and writes them to a file.
	 * 
	 * @param engine the engine
	 * @param editor the editor
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" }) void write(Engine engine , Editor editor) {

		try(CSTextIO writer = CSTextIO.createWriter(CSFile.makeFile(directory, fileName))) {

			CSSSProject currentProject = engine.currentProject();
			int[] windowSize = engine.windowSize();
			int[] windowPosition = engine.getWindowPosition();
			float[] cameraTranslation = engine.getCameraTranslation();
			UITheme theme = engine.currentTheme();
			String themeName;
			if(theme != null) themeName = theme.name();
			else themeName = "null";
				
			var values = Map.ofEntries(
				Map.entry(targetFPS, engine.realtimeTargetFPS()),
				Map.entry(BGWidth , IndexTexture.backgroundWidth),
				Map.entry(BGHeight, IndexTexture.backgroundHeight),
				Map.entry(stackSize, editor.undoCapacity()) ,
				Map.entry(wasFullScreen , engine.isFullscreen()) ,
				Map.entry(previousProject , currentProject != null ? currentProject.name() : "null") ,
				Map.entry(windowWidth, windowSize[0]) ,
				Map.entry(windowHeight, windowSize[1]) ,
				Map.entry(windowX, windowPosition[0]) ,
				Map.entry(windowY, windowPosition[1]) ,
				Map.entry(cameraX, cameraTranslation[0]) ,
				Map.entry(cameraY, cameraTranslation[1]) ,
				Map.entry(cameraZoom , engine.camera().zoom()) ,
				Map.entry(currentTheme, themeName) ,
				Map.entry(regionLayerMode , Editor.theSelectAreaBrush.layerMode().name()) ,
				Map.entry(selectionShape , Editor.theSelectAreaBrush.selectionShape().name()) ,
				Map.entry(rotationStep , Editor.theSelectAreaBrush.rotationStep().name()) ,
				Map.entry(layoutHorizontalGap , ArtboardLayout.settings().horizontalGap()) ,
				Map.entry(layoutLooseHorizontalGap , ArtboardLayout.settings().looseHorizontalGap()) ,
				Map.entry(layoutVerticalGap , ArtboardLayout.settings().verticalGap()) ,
				Map.entry(layoutMixLoose , ArtboardLayout.settings().mixLoose()) ,
				Map.entry(layoutBigArtboardBelow , ArtboardLayout.settings().bigArtboardBelow())
			);
				
			writer.putMap("Stats", values, String::toString, String::valueOf);
			
			Object[] entries = Control.controls.stream()
				.map(control -> Map.entry(control.name, control.key() + (control.isKeyboard() ? "K" : "M")))
				.toArray();
			
			Entry[] cast = new Entry[entries.length];
			for(int i = 0 ; i < entries.length ; i++) cast[i] = (Entry)entries[i];
			
			writer.putMap("Controls", Map.ofEntries(cast), String::valueOf, String::valueOf);			
			
		} catch (IOException e) {
			
			e.printStackTrace();
			
		}
		
	}
	
	/**
	 * Reads only the settings that change how exports look, the artboard layout and the size of the checkered background, for the command
	 * line mode. Nothing else is applied, so the previous project isn't opened, and the command line mode never writes the file.
	 */
	void readForCli() {

		if(!Files.exists(Paths.get(directory.getVirtualPath() + fileName))) return;

		try(CSTextIO reader = CSTextIO.createReader(new File(directory.getVirtualPath() + fileName))) {

			Map<String , String> stats = reader.getMap(HashMap::new, String::toString, String::valueOf).map();
			applyLayout(stats);
			applyCheckerSize(stats);

		} catch (Exception e) {

			//the defaults are used instead, as when there is no settings file
			Logging.syserrln("The user settings couldn't be read, so the default layout is used: " + e.getMessage());

		}

	}

	/*
	 * Sets the artboard layout from the settings. A missing or unreadable value keeps the default.
	 */
	private static void applyLayout(Map<String , String> stats) {

		ArtboardLayout.Settings layout = ArtboardLayout.settings();
		try {

			layout = new ArtboardLayout.Settings(
				Integer.parseInt(stats.getOrDefault(layoutHorizontalGap , String.valueOf(layout.horizontalGap()))) ,
				Integer.parseInt(stats.getOrDefault(layoutLooseHorizontalGap , String.valueOf(layout.looseHorizontalGap()))) ,
				Integer.parseInt(stats.getOrDefault(layoutVerticalGap , String.valueOf(layout.verticalGap()))) ,
				Boolean.parseBoolean(stats.getOrDefault(layoutMixLoose , String.valueOf(layout.mixLoose()))) ,
				Boolean.parseBoolean(stats.getOrDefault(layoutBigArtboardBelow , String.valueOf(layout.bigArtboardBelow())))
			);
			ArtboardLayout.settings(layout);

		} catch(NumberFormatException e) {}

	}

	/*
	 * Sets the size of the checkered background's squares from the settings.
	 */
	private static void applyCheckerSize(Map<String , String> stats) {

		if(stats.containsKey(BGWidth)) IndexTexture.backgroundWidth = Integer.parseInt(stats.get(BGWidth));
		if(stats.containsKey(BGHeight)) IndexTexture.backgroundHeight = Integer.parseInt(stats.get(BGHeight));

	}

	/**
	 * Reads user setting data from the file and stores in the engine.
	 *
	 * @param engine the engine
	 * @param editor the editor
	 */
	void read(Engine engine , Editor editor) {
		
		if(!Files.exists(Paths.get(directory.getVirtualPath() + fileName))) return;
		
		try(CSTextIO reader = CSTextIO.createReader(new File(directory.getVirtualPath() + fileName))) {
			
			Map<String , String> stats = reader.getMap(HashMap::new, String::toString, String::valueOf).map();
			Map<String , String> controls = reader.getMap(HashMap::new, String::toString, String::valueOf).map();
			
			//the layout is set before the project loads and arranges
			applyLayout(stats);

			if(stats.containsKey(targetFPS)) engine.setRealtimeTargetFPS(Integer.parseInt(stats.get(targetFPS)));
			applyCheckerSize(stats);
			if(stats.containsKey(stackSize)) editor.setUndoAndRedoCapacity(Integer.parseInt(stats.get(stackSize)));
			if(stats.containsKey(wasFullScreen)) {

				if(Boolean.parseBoolean(stats.get(wasFullScreen))) engine.toggleFullScreen();
				else {

					if(stats.containsKey(windowWidth)) {
						
						int width = Integer.parseInt(stats.get(windowWidth));
						int height = Integer.parseInt(stats.get(windowHeight));
						engine.setWindowSize(width , height);
						
					}
					
					if(stats.containsKey(windowX)) {

						int x = Integer.parseInt(stats.get(windowX));
						int y = Integer.parseInt(stats.get(windowY));
						//monitors left of or above the primary one have negative coordinates; the engine moves the window back if it's off screen
						engine.setWindowPosition(x , y);
						
					}					

				}

			}
			
			if(stats.containsKey(previousProject)) {
				
				String previousProject = stats.get(UserSettings2.previousProject);
				if(!previousProject.equals("null")) {
										
					//projects are saved as CTSP3 now, so a CTSP3 file of the name is the newest
					if(CTSPFile.projectExists(previousProject , CTSP3File.FILE_EXTENSION)) {

						engine.loadProject(previousProject , CTSP3File.FILE_EXTENSION);

					} else if(CTSPFile.projectExists(previousProject , CTSPFile.DEFAULT_FILE_EXTENSION)) {

						engine.loadProject(previousProject , CTSPFile.DEFAULT_FILE_EXTENSION);
						
					} else if(CTSPFile.projectExists(previousProject, CTSP2File.FILE_EXTENSION)) {
						
						engine.loadProject(previousProject, CTSP2File.FILE_EXTENSION);
						
					} 
					
				} 
				
			}
			
			if(stats.containsKey(cameraX)) {
				
				float x = Float.parseFloat(stats.get(cameraX));
				float y = Float.parseFloat(stats.get(cameraY));
				float zoom = Float.parseFloat(stats.get(cameraZoom));
				engine.camera().translate(x, y , 0f);
				engine.camera().zoom(zoom);
				
			}
			
			if(stats.containsKey(currentTheme)) {
				
				String theme = stats.get(currentTheme);
				if(!theme.equals("null")) engine.setTheme(theme);
								
			}
			
			if(stats.containsKey(regionLayerMode)) {

				//a name from a newer or older version keeps the default
				try {

					Editor.theSelectAreaBrush.layerMode(RegionLayerMode.valueOf(stats.get(regionLayerMode)));

				} catch(IllegalArgumentException e) {}

			}

			if(stats.containsKey(selectionShape)) {

				try {

					Editor.theSelectAreaBrush.selectionShape(SelectionShape.valueOf(stats.get(selectionShape)));

				} catch(IllegalArgumentException e) {}

			}

			if(stats.containsKey(rotationStep)) {

				try {

					Editor.theSelectAreaBrush.rotationStep(RotationStep.valueOf(stats.get(rotationStep)));

				} catch(IllegalArgumentException e) {}

			}

			Set<Entry<String , String>> entries = controls.entrySet();
			HashMap<String , Control> mapControls = new HashMap<>();
			
			for(Control x : Control.controls) mapControls.put(x.name, x);
			for(Entry<String , String> x : entries) {

				Control currentControl = mapControls.remove(RENAMED_CONTROLS.getOrDefault(x.getKey() , x.getKey()));
				//a control that no longer exists must not stop the rest of the settings from loading
				if(currentControl == null) continue;
				String fileControlValue = x.getValue();
				currentControl.isKeyboard = fileControlValue.endsWith("K");
				currentControl.key = Integer.parseInt(fileControlValue, 0, fileControlValue.length() - 1, 10);
				
			}
			
		} catch (Exception e) {

			e.printStackTrace();
			
		} 
		
	}
		
}