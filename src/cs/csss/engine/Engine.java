package cs.csss.engine;

import static cs.csss.engine.Logging.*;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;
import static org.lwjgl.glfw.GLFW.glfwGetMonitorWorkarea;
import static org.lwjgl.glfw.GLFW.glfwGetMonitors;
import static org.lwjgl.glfw.GLFW.glfwGetPrimaryMonitor;
import static org.lwjgl.nuklear.Nuklear.nk_window_is_any_hovered;
import static org.lwjgl.opengl.GL11C.GL_BLEND;
import static org.lwjgl.opengl.GL11C.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11C.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.glBlendFunc;
import static org.lwjgl.opengl.GL11C.glClear;
import static org.lwjgl.opengl.GL11C.glClearColor;
import static org.lwjgl.opengl.GL11C.glEnable;
import static org.lwjgl.opengl.GL11C.glViewport;
import static org.lwjgl.opengl.GL14C.GL_FUNC_ADD;
import static org.lwjgl.opengl.GL14C.glBlendEquation;
import static org.lwjgl.stb.STBImageWrite.stbi_flip_vertically_on_write;

import java.awt.Desktop;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkDrawList;
import org.lwjgl.nuklear.NkDrawCommand;
import org.lwjgl.nuklear.NkPluginFilter;
import org.lwjgl.nuklear.NkStyle;
import org.lwjgl.nuklear.NkPopupState;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.nuklear.NkWindow;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Configuration;
import com.codedisaster.steamworks.SteamAPI;
import com.codedisaster.steamworks.SteamException;
import com.codedisaster.steamworks.SteamFriends.OverlayToWebPageMode;
import com.codedisaster.steamworks.SteamUGC.MatchingUGCType;
import com.codedisaster.steamworks.SteamUGC.UserUGCList;
import com.codedisaster.steamworks.SteamUGC.UserUGCListSortOrder;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.cli.CliArguments;
import cs.csss.cli.CliSession;
import cs.csss.cli.CliUsageException;
import cs.csss.editor.Editor;
import cs.csss.editor.ScriptApi;
import cs.csss.editor.ScriptType;
import cs.csss.editor.brush.Select_AreaBrush;
import cs.csss.editor.event.CreateAnimationEvent;
import cs.csss.editor.event.CreateArtboardEvent;
import cs.csss.editor.event.CreateTileSetEvent;
import cs.csss.editor.event.MoveLayerRankEvent;
import cs.csss.editor.event.ReorderControlPointEvent;
import cs.csss.editor.event.RenameAnimationEvent;
import cs.csss.editor.event.RenameTileSetEvent;
import cs.csss.editor.event.LoadTileSetEvent;
import cs.csss.editor.event.TileSetChangeEvent;
import cs.csss.editor.event.UnloadTileSetEvent;
import cs.csss.project.LevelMap;
import cs.csss.project.TileLibrary;
import cs.csss.project.io.TileSetExporter;
import cs.csss.ui.menus.ExportTileSetMenu;
import cs.csss.ui.menus.LoadTileSetMenu;
import cs.csss.ui.menus.TerrainEditorMenu;
import net.ss.tiles.CtstReader;
import net.ss.tiles.LoadedTileSet;
import net.ss.tiles.TileGroup;
import net.ss.tiles.map.Edit;
import net.ss.tiles.map.EditBatch;
import net.ss.tiles.map.EditSink;
import net.ss.tiles.map.TileLayer;
import cs.csss.editor.event.RenameArtboardEvent;
import cs.csss.editor.event.ShutDownProjectEvent;
import cs.csss.editor.line.PointLine;
import cs.csss.misc.files.CSFile;
import cs.csss.misc.files.CSFolder;
import cs.csss.misc.graphics.memory.GPUMemoryViewer;
import cs.csss.misc.ui.CTSS;
import cs.csss.misc.ui.UICustomizer;
import cs.csss.project.Animation;
import cs.csss.project.TileSet;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.VisualLayer;
import cs.csss.project.TextNote;
import cs.csss.project.io.CTSP2File;
import cs.csss.project.io.CTSP3File;
import cs.csss.project.io.CTSPFile;
import cs.csss.project.io.ImageImporter;
import cs.csss.project.io.ProjectExporterUI;
import cs.csss.steamworks.SpriteStudioSteamFriendsCallbacks;
import cs.csss.steamworks.SpriteStudioSteamUserCallbacks;
import cs.csss.steamworks.SpriteStudioSteamWorkshopCallbacks;
import cs.csss.steamworks.WorkshopDownloadHelper;
import cs.csss.steamworks.WorkshopTrust;
import cs.csss.steamworks.WorkshopUploadHelper;
import cs.csss.ui.menus.ArtboardMenu;
import cs.csss.ui.menus.BreakApartMenu;
import cs.csss.ui.menus.CheckeredBackgroundSettingsMenu;
import cs.csss.ui.menus.DetailedInputBox;
import cs.csss.ui.menus.Dialogue;
import cs.csss.ui.menus.DialogueInputBox;
import cs.csss.ui.menus.DroppedFileAcceptingDialogue;
import cs.csss.ui.menus.LineByLineNotificationBox;
import cs.csss.ui.menus.LoadProjectMenu;
import cs.csss.ui.menus.ModifyControlsMenu;
import cs.csss.ui.menus.NewAnimationMenu;
import cs.csss.ui.menus.LayerTypeMenu;
import cs.csss.ui.menus.TagTypeMenu;
import cs.csss.ui.menus.EnumerationMenu;
import cs.csss.ui.menus.OverlapTesterMenu;
import cs.csss.ui.menus.ApplyNonVisualValueMenu;
import cs.csss.ui.menus.NewProjectMenu;
import cs.csss.ui.menus.NewScriptMenu;
import cs.csss.ui.menus.NewVisualLayerMenu;
import cs.csss.ui.menus.RenameMenu;
import cs.csss.ui.menus.NotificationBox;
import cs.csss.ui.menus.ConfirmationBox;
import cs.csss.ui.menus.SelectScriptMenu;
import cs.csss.ui.menus.SteamWorkshopItemUpdateMenu;
import cs.csss.ui.menus.SteamWorkshopItemUploadMenu;
import cs.csss.ui.menus.WorkshopUploadProgressWindow;
import cs.csss.ui.menus.ThemeSelector;
import cs.csss.ui.menus.TextMenu;
import cs.csss.ui.utils.UIUtils;
import cs.ext.steamworks.BadQueryException;
import cs.ext.steamworks.SteamLanguages;
import cs.ext.steamworks.SteamApplicationData;
import cs.ext.steamworks.Steamworks;
import cs.ext.steamworks.UGC;
import cs.ext.steamworks.UGCQuery;
import cs.ext.steamworks.WorkshopItemIDAndInfo;
import sc.core.SCControls;
import sc.core.SCDebugging;
import sc.core.SCDisplay;
import sc.core.SCGLFWWindow;
import sc.core.SCShutDown;
import sc.core.binary.SCGraphic;
import sc.core.binary.SCTTF;
import sc.core.graphics.SCOrthographicCamera;
import sc.core.graphics.nanovg.SCCoordinateSpace;
import sc.core.graphics.nanovg.SCNanoVG;
import sc.core.graphics.nanovg.SCNanoVGFrame;
import sc.core.graphics.nanovg.SCWorldToScreenCoordinateConverter;
import sc.core.ui.SCNuklear;
import sc.core.ui.prefabs.SCBasicInputBox;
import sc.core.utils.SCConcurrentTemporal;
import sc.core.utils.SCTimer;

/**
 * Engine is the driver of the application. It contains initialization, the main loop, and handles some program level behavior such as 
 * controls, settings, rendering, memory freeing, etc. 
 * <P>
 * 	The general structure of this application is:<br>
 * 	<ul>	
 * 		<li> 
 * 			Engine
 *		  	<ol>
 *		  		<li>
 *		  			Editor
 *		  			<ul>
 *		  				<li> Brush </li>
 *		  				<li> Event </li>
 *		  				<li> UI </li>
 *		  			</ul>
 *		  		</li>
 *		  		<li>
 *		  			Project
 *		  			<ul>
 *		  				<li> Artboard </li>
 *		  				<li> Visual Layer </li>
 *		  				<li> Nonvisual Layer </li>
 *		  				<li> Animation </li>
 *		  			</ul>
 *		  		</li>
 *		  	</ol>
 *		</li>
 * 	</ul>
 * </p>	
 * 
 * @author Chris Brown
 *
 */
public final class Engine implements SCShutDown {

	/**
	 * Thread pool for the application.
	 */
	public static final ExecutorService THE_THREADS = Executors.newCachedThreadPool();
	
	/**
	 * Scheduler object that can receive code and execute it based on some predicate.
	 */
	public static final SCConcurrentTemporal THE_TEMPORAL = new SCConcurrentTemporal();
	
	/**
	 * Version of the current application distribution.
	 */
	public static final String VERSION_STRING = "1.0.0";

	/**
	 * Display creation constants.
	 */
	private static final boolean SHOW_WINDOW_ON_START = true;

	/**
	 * Bytes for the draw commands Nuklear makes each frame, one per change of clip rectangle or texture. Once it fills, Nuklear adds
	 * everything after to the last command, clipped to that command's rectangle, so the last UIs drawn (usually dialogues) lose parts.
	 */
	private static final int NUKLEAR_COMMAND_BUFFER_CAPACITY = 96 * 1024;

	/**
	 * Whether the renderer runs in its own thread. Enabled with the {@code -mt} argument.
	 */
	private static boolean multithreadRenderer = false;
	
	/**
	 * Containers for program files and assets.
	 */
	public static final CSFolder
		assetsRoot = CSFolder.establishRoot("assets") ,
		dataRoot = CSFolder.establishRoot("data") ,
		programRoot = CSFolder.establishRoot("program") ,
		exportsRoot = CSFolder.establishRoot("exports") ,
		debugRoot = CSFolder.establishRoot("debug");
	
	private static boolean isDebug = false , useSteam = true , overrideShutDown = false;

	/**
	 * Sprite Studio's Steam app ID.
	 */
	public static final int STEAM_APP_ID = 2616440;

	/**
	 * The first argument that starts Sprite Studio in its command line mode, which runs commands without the window. See
	 * {@link cs.csss.cli.CliSession CliSession}.
	 */
	public static final String CLI_SWITCH = "-cli";

	//whether Sprite Studio runs in its command line mode, and that mode's arguments
	private static boolean cliMode = false;
	private static CliArguments cliArguments;
	//the real standard output, which carries only the command line mode's results; System.out is pointed at standard error in that mode
	private static PrintStream cliResults;
	//receives notifications in the command line mode, which has no UI to show them in
	private static volatile Consumer<String> cliNotices;

	private static String overrideShutDownReason;
	
	private static Throwable overrideShutDownStackError;
	
	private static int nextRenderKey = 1;
	
	/**
	 * Contains reserved strings that cannot be used as script names, and are script names that cannot be uploaded to the Workshop.
	 */
	public static final List<String> reservedScriptNames = List.of(
		"" , 
		".py" ,
		"__ExampleArtboardScript.py" ,
		"__ExampleProjectScript.py" ,
		"__SimpleBrush.py" ,
		"__DiagonalBrush.py"
	);
	
	/**
	 * Called from the main method to do any initialization that must occur before any other code from the program is invoked.
	 * 
	 * @param programArgs arguments to the main method
	 */
	static void preinitialize(final String[] programArgs) {

		preinitialize(programArgs , System.out);

	}

	/**
	 * Called from the main method to do any initialization that must occur before any other code from the program is invoked.
	 *
	 * @param programArgs arguments to the main method
	 * @param standardOutput the real standard output, which carries the command line mode's results; {@link Launch} points System.out at
	 * 						 standard error in that mode before this class is loaded
	 */
	static void preinitialize(final String[] programArgs , PrintStream standardOutput) {

		boolean cli = programArgs.length > 0 && programArgs[0].equals(CLI_SWITCH);
		if(cli) cliResults = standardOutput;

		/*
		 * In kilobytes, and must be set before any thread makes its MemoryStack. STEEL allocates Nuklear's draw command buffer
		 * (NUKLEAR_COMMAND_BUFFER_CAPACITY) on the render thread's stack, so the default 64 KB stack would leave little room for it.
		 */
		Configuration.STACK_SIZE.set(256);

		//initialize logging
		try {
			
			//the command line mode prints the version once it knows whether -d asks for logs
			Logging.initialize(false , !cli);
						
		} catch(IOException e) {
			
			e.printStackTrace();
			throw new IllegalStateException("Failed to start Logging.");
			
		}
		
		//parse arguments
		if(cli) preinitializeCli(Arrays.copyOfRange(programArgs , 1 , programArgs.length));
		else {

			List<String> args = List.of(programArgs);
			if(!args.isEmpty()) sysDebugln("args: " + args);
			if(args.contains("-d")) preinitializeDebug();
			if(args.contains("-ns")) useSteam = false;
			if(args.contains("-mt")) multithreadRenderer = true;

		}

		stbi_flip_vertically_on_write(true);
		SCGraphic.setFlipVerticallyOnLoad(false);

		//load the ControlChord class and Hotkey classes for the purposes of the user settings2
		Hotkey.SELECT_AREA_HOTKEY.isKeyboard();
		ControlChord.NEW_PROJECT.isKeyboard();

		if(cli) finishPreinitializingCli();

	}

	/*
	 * Enters the command line mode and parses its arguments. A usage error ends the program before anything starts.
	 */
	private static void preinitializeCli(String[] arguments) {

		cliMode = true;
		//Steam would count every run as the user using Sprite Studio, and would relaunch the program through Steam if Steam didn't start it
		useSteam = false;
		//render code runs inline on the main thread, which the command line mode relies on
		multithreadRenderer = false;

		try {

			cliArguments = CliArguments.parse(arguments);

		} catch(CliUsageException e) {

			System.err.println("error: " + e.getMessage());
			System.err.println("Run SpriteStudioCLI.bat -help for the commands.");
			System.exit(CliSession.EXIT_USAGE);

		}

		/*
		 * Logs aren't errors, but System.out is standard error here so that standard output carries only results. So with -d, logs go to
		 * standard output as ordinary lines, which don't start with ok: or error:; without it, they aren't printed. STEEL Core's warnings
		 * stay on standard error.
		 */
		PrintStream log = cliArguments.debug() ? cliResults : null;
		Logging.logTo(log);
		SCDebugging.setPrintStreams(log != null ? List.of(log) : List.of() , List.of(System.err));
		Logging.printVersion();

		if(cliArguments.debug()) preinitializeDebug();
		sysDebugln("args: " + List.of(arguments));

	}

	/*
	 * Answers commands that need no project, such as -help, without starting OpenGL, and otherwise checks that Sprite Studio's files can be
	 * found from the working folder.
	 */
	private static void finishPreinitializingCli() {

		int code = CliSession.runWithoutEngine(cliArguments , cliResults);
		if(code >= 0) System.exit(code);

		//the shaders, like everything else, are found from the working folder, which SpriteStudioCLI.bat sets to Sprite Studio's folder
		if(!new File("assets/shaders").isDirectory()) {

			System.err.println(
				"error: Sprite Studio's files weren't found in " + new File("").getAbsolutePath() + ". Start the command line mode with " +
				"SpriteStudioCLI.bat, which runs it from Sprite Studio's folder."
			);

			System.exit(CliSession.EXIT_START);

		}

	}

	/**
	 * Returns whether Sprite Studio is running in its command line mode, which has no window or UI.
	 *
	 * @return Whether this is the command line mode.
	 */
	public static boolean isCli() {

		return cliMode;

	}

	/**
	 * Sets what receives notifications in the command line mode, which has no UI to show them in. The command line session reports them
	 * as warnings of the command that caused them.
	 *
	 * @param receiver receives each notification's text, or {@code null}
	 */
	public static void cliNotices(Consumer<String> receiver) {

		cliNotices = receiver;

	}

	/*
	 * Reports a notification in the command line mode, to the session if it is listening and to standard error otherwise.
	 */
	private static void noticeInCli(String title , String message) {

		String text = title + ": " + message;
		Consumer<String> receiver = cliNotices;
		if(receiver != null) receiver.accept(text);
		else Logging.syserrln(text);

	}
		
	/**
	 * Invoked when the {@code -d} argument is passed to the program, the enable debug argument.
	 */
	private static void preinitializeDebug() { 
		
		isDebug = true;		
		sysDebugln("[COLDSTEEL SPRITE STUDIO DEBUG ENABLED]");		
		Configuration.DEBUG_MEMORY_ALLOCATOR.set(true);
				
	}

	/**
	 * Returns a unique render key for use with render post methods.
	 * 
	 * @return New key to serve as an identifier for code posted to the renderer. 
	 */
	public static int requestRenderEventKey() {
		
		return nextRenderKey++;
		
	}
	
	/**
	 * Returns whether this runtime is in debug mode.  
	 * 
	 * @return {@code true} if this runtime is in debug mode.
	 */
	public static boolean isDebug() {

		return isDebug;

	}

	/**
	 * In debug mode, logs when the last UI render used every Nuklear draw command, meaning some of the UI was drawn with the wrong clip
	 * rectangle. Call right after rendering the UI, while Nuklear's draw list still describes that render.
	 */
	@RenderThreadOnly private void warnIfNuklearCommandBufferFull() {

		if(!isDebug) return;
		//LWJGL doesn't expose the draw list, so it's read at its offset in the context
		int used = NkDrawList.create(display.nuklear().context().address() + NkContext.DRAW_LIST).cmd_count();
		boolean full = used >= NUKLEAR_COMMAND_BUFFER_CAPACITY / NkDrawCommand.SIZEOF;
		//logged only when it starts being full, rather than every frame
		if(full && !nuklearCommandBufferWasFull) sysDebugln("Nuklear draw command buffer is full (" + used + " commands).");
		nuklearCommandBufferWasFull = full;

	}

	private boolean nuklearCommandBufferWasFull = false;
	
	/**
	 * Returns whether the Steam API was initialized.
	 * 
	 * @return {@code true} if Steam was initialized.
	 */
	public boolean isSteamInitialized() {
		
		return useSteam && steam.initialized();
		
	}
	
	/**
	 * Returns whether Steam is initialized, notifying the user that Steam features are unavailable if it is not.
	 *
	 * @return {@code true} if Steam is initialized.
	 */
	private boolean checkSteamAvailable() {

		if(isSteamInitialized()) return true;
		newNotificationBox("Steam Unavailable" , "Steam is not running, so Workshop features cannot be used.");
		return false;

	}

	/**
	 * Returns whether the given string {@code equals} any elements of {@link Engine#reservedScriptNames}.
	 * 
	 * @param name name of a script
	 * @return {@code true} if {@code name} equals one of the reserved script names.
	 */
	public static boolean isReservedScriptName(String name) {
		
		for(String x : reservedScriptNames) if(x.equals(name)) return true;
		for(String x : reservedScriptNames) if(x.length() > 3 && name.equals(x.substring(0 , x.length() - 3))) return true;		
		return false;
		
	}
	
	/**
	 * Signals to the engine to begin shutting down because of a fatal error.
	 * 
	 * @param reason String representing the reason for the shut down
	 * @param error stack trace resulting in the error
	 */
	public static void overrideBeginShutDown(String reason , Throwable error) {
		
		overrideShutDown = true;
		overrideShutDownReason = reason;
		overrideShutDownStackError = error;
		
	}
	
	private static void onOverrideShutDown() {
		
		Logging.syserr(overrideShutDownReason);
		overrideShutDownStackError.printStackTrace(fileErr);
				
	}
	
	/**
	 * Frees static memory associated with COLDSTEEL Core and the program.
	 */
	static void finalShutDown() {
		
		//any deferred shutdown events.
		THE_TEMPORAL.updateAllEvents();
		THE_THREADS.shutdown();
		SCDisplay.finish();
		
	}
	
	private final SCDisplay<Integer> display;
	private final CSSSRenderer renderer;
	//converts screen coordinates to world coordinates through the camera, given the framebuffer's size, which the camera's projection uses
	private SCWorldToScreenCoordinateConverter screenToWorld;
	private final Vector2f screenToWorldResult = new Vector2f();
	private volatile int framebufferWidth , framebufferHeight;
	private final Editor editor;

	//approvals of Workshop scripts, read from disk on first use and freed by shutDown
	private final WorkshopTrust workshopTrust = new WorkshopTrust();
	private Future<?> renderScene;
	
	private CSSSProject currentProject;

	private int cameraMoveSpeed = 1;

	private boolean 
		isFullScreen = false ,
		/**
		 * Used to track when the mouse was pressed over a UI element
		 */
		wasMousePressedOverUI = false ,
		/**
		 * Used to track whether we should be in real time mode or event driven mode.
		 */
		realtimeMode = false;

	private int realtimeTargetFPS = 60;
	private double realtimeFrameTime = 1000.0 / realtimeTargetFPS;

 	private SCTimer frameTimer = new SCTimer();
 	
	private final UserSettings2 settings2 = new UserSettings2();
	
	private final SCNanoVG nanoVG;

	private Steamworks steam;
	
	private final CursorDragManager cursorDragManager;
	
	private NkStyle defaultStyle = NkStyle.malloc();
	
	private UITheme currentTheme;
	
	private SCTTF currentFont;

	//the command line mode's exit code, see CliSession
	private int exitCode = 0;

	/**
	 * Constructs the engine and initializes its members.
	 * <p>
	 * 	This constructor creates and initializes directories the program uses, creates a window, OpenGL context and UI factory, camera, 
	 * 	the control system, the Python interpreter, the editor, which provides tools to create art, and sets other peripheral callbacks. 
	 * </p>
	 */
	Engine() {
		
		//early exit because we need to restart for Steam
		if(useSteam && !initializeSteam()) { 
			
			nanoVG = null;
			display = null;
			renderer = null;
			editor = null;
			cursorDragManager = null;
			return;
						
		}
		
		initializeDirectories();

		if(cliMode) {

			/*
			 * Artboards and palettes are textures, so the command line mode still needs OpenGL. A hidden window gives it a context, and
			 * no font face means no Nuklear. NanoVG is kept because the exporter draws in a NanoVG frame.
			 */
			display = SCDisplay.create(null , "COLDSTEEL's Sprite Studio" , 800 , 600 , false , false , 111 , 222 , 333);
			renderer = new CSSSRenderer(display.renderer());
			setOnFramebufferResize();
			nanoVG = display.addNano(true , 444);
			nanoVG.coordinateSpace(SCCoordinateSpace.WORLD_COORDINATE_SPACE);
			openGLStateInitialize();
			editor = Editor.headless(this , display);
			//only what changes how exports look; the file is never written in this mode
			settings2.readForCli();
			cursorDragManager = null;
			CSSSException.registerTheEngine(this);
			return;

		}

		currentFont = new SCTTF("assets/fonts/current.ttf");
				
		display = SCDisplay.create(
			currentFont.newFace(16, 256), 
			"COLDSTEEL's Sprite Studio", 
			800, 
			600, 
			multithreadRenderer,
			SHOW_WINDOW_ON_START, 
			111,
			222,
			333
		);

		renderer = new CSSSRenderer(display.renderer());
		setOnFramebufferResize();

		SCNuklear nuklear = display.nuklear();
		nuklear.commandBufferCapacity(NUKLEAR_COMMAND_BUFFER_CAPACITY);
		nuklear.vertexBufferSize(1024 * 1024);
		
		UIUtils.setFontWidthGetter(nuklear.font().width());
		defaultStyle.set(nuklear.context().style());

		nanoVG = display.addNano(true, 444);
		nanoVG.coordinateSpace(SCCoordinateSpace.WORLD_COORDINATE_SPACE);

		setControlCallback();
						
		openGLStateInitialize();
		
		editor = new Editor(this , display);
		
		settings2.read(this , editor);

		setOnScroll();	
		setOnMouseInput();		
		setOnFileDrop();
		setOnIconify();

		cursorDragManager = new CursorDragManager();

		enqueueRender();	
		
		CSSSException.registerTheEngine(this); 
		
	}
	
	/**
	 * Contains the main loop of the application.
	 * 
	 * <p>
	 * 	Typically, Sprite Studio runs on a largely event driven architecture and will 'wait' for inputs to be sent from peripherals before running a 
	 * 	main loop iteration. It is also possible however to run in a more realtime mode, in which a fixed number of loop iterations occur every second.
	 * </p>
	 */
	void run() {

		//early out for steam
		if(display == null) return;

		if(cliMode) {

			//without the GL state and shaders nothing could be drawn or exported
			if(overrideShutDown) {

				onOverrideShutDown();
				exitCode = CliSession.EXIT_START;
				return;

			}

			exitCode = CliSession.run(this , editor , cliArguments , cliResults);
			return;

		}

		SCGLFWWindow<Integer> window = display.window();
		while(!overrideShutDown && window.persist()) {

			awaitFrame();

			getInputs();
			
			controlEvents();
			
			editor.update();
			
			runProjectFreemove();
			
			THE_TEMPORAL.updateAllEvents();
			
			renderScene();
			
			cursorDragManager.update(getCursorWorldCoords());
			
			if(isSteamInitialized()) SteamAPI.runCallbacks();

			realtimeFrameLockup();
			
		}
		
		if(overrideShutDown) onOverrideShutDown();
		
	}

	/**
	 * Returns the code the command line mode exits with, see {@link CliSession}. It is 0 outside that mode.
	 *
	 * @return The exit code.
	 */
	int exitCode() {

		return exitCode;

	}

	/**
	 * Waits for the previously enqueued frame to finish rendering. When the renderer runs in its own thread, the frame reads the UI,
	 * camera, and project, so it must finish before the main thread processes inputs and modifies that state again.
	 */
	private void awaitFrame() {

		if(renderScene == null) return;

		try {

			renderScene.get();

		} catch (InterruptedException | ExecutionException e) {

			e.printStackTrace();

		}

	}

	private void renderScene() {
		
		if(renderScene.isDone()) { 
			
			enqueueRender();
			
		}

	}
	
	private void enqueueRender() {

		display.nuklear().update();
		SCOrthographicCamera camera = display.camera();
		
		renderScene = renderer.post(() -> {

			glClear(GL_COLOR_BUFFER_BIT);
			//NanoVG modifies blending
			glBlendFunc(GL_SRC_ALPHA , GL_ONE_MINUS_SRC_ALPHA);

			try(SCNanoVGFrame frame = nanoVG.getFrame()) {

				if(currentProject != null) {
	
					CSSSProject.currentShader().updatePassVariables(camera.projection() , camera.viewTranslation());
					
					currentProject.renderAllArtboards(CSSSProject.currentShader());
					editor.renderTextNotes(camera.projection() , camera.viewTranslation());
					
					editor.renderSelectingBrushRender();				
					editor.renderSelectingBrushBounder(frame);
					editor.renderBreakApartPreview(frame);
					editor.renderNVQOverlays(frame);
					editor.renderAddFrameBrush(frame);
					editor.renderLevelTilesOverlay(frame);
					editor.renderModifyingBrushBounder(frame);

				}

				editor.renderNanoVGCallbacks(frame);
				
			} catch(Exception e) {
				
				e.printStackTrace();
				
			}
			
			//the animation panel shows its current frame as an image, so the frame is drawn into that image before the UI is rendered
			if(currentProject != null && editor.isAnimationPanelShowing()) try {

				Animation current = currentProject.currentAnimation();
				if(current != null) {

					editor.animationPanel().renderPreview(current);
					CSSSProject.currentShader().updatePassVariables(camera.projection() , camera.viewTranslation());

				}

			} catch(Exception e) {

				e.printStackTrace();

			}

			//the tile set panel shows its tiles as images too
			if(currentProject != null && editor.isTileSetPanelShowing()) try {

				//only after drawing is the artboard shader bound, and holding the thumbnails' matrices
				if(editor.renderTileThumbnails()) CSSSProject.currentShader().updatePassVariables(camera.projection() , camera.viewTranslation());

			} catch(Exception e) {

				e.printStackTrace();

			}

			//the terrain editor's thumbnails, drawn only while one is open and they are out of date
			if(currentProject != null) try {

				if(editor.renderTerrainThumbnails()) CSSSProject.currentShader().updatePassVariables(camera.projection() , camera.viewTranslation());

			} catch(Exception e) {

				e.printStackTrace();

			}

			//the RHS panel shows thumbnails of the artboards in view, which are drawn into textures before the UI is rendered too
			if(currentProject != null) try {

				editor.rightSidePanel().renderThumbnails();
				CSSSProject.currentShader().updatePassVariables(camera.projection() , camera.viewTranslation());

			} catch(Exception e) {

				e.printStackTrace();

			}

			//render UI
			display.nuklear().render(true);
			warnIfNuklearCommandBufferFull();

			//the panel edge resizers, whose triangles are drawn over the UI
			try {

				editor.updateResizers(display.nuklear().context());

			} catch(Exception e) {

				e.printStackTrace();

			}

			try {

				windowSwapBuffers();
					
			} catch (Exception e) {
				
				e.printStackTrace();
				
			}
			
		});
		
	}
	
	/**
	 * Gets inputs to the program based on the state of {@link Engine#realtimeMode realtimeMode}.
	 */
	private void getInputs() {

		if(realtimeMode) { 
			
			SCGLFWWindow.pollEvents();
			frameTimer.start();
			
		} else SCGLFWWindow.waitEvents();
		
		SCControls.updateAllControls();
		display.nuklear().updateInput();
		//Nuklear scrolls the focused window wherever the cursor is, so a scroll is discarded unless the cursor is over that window
		NkContext context = display.nuklear().context();
		NkVec2 scroll = context.input().mouse().scroll_delta();
		if((scroll.x() != 0 || scroll.y() != 0) && !isCursorOverFocusedUI(context)) scroll.set(0 , 0);

	}

	/**
	 * Returns whether the cursor is over the focused Nuklear window, or the popup, menu or combo box it has open. Nuklear's own hover check
	 * only covers groups and popups, not a window itself, which is why this is needed.
	 */
	private boolean isCursorOverFocusedUI(NkContext context) {

		//LWJGL doesn't expose the focused window, so its pointer is read at its offset in the context
		NkWindow focused = NkWindow.createSafe(MemoryUtil.memGetAddress(context.address() + NkContext.ACTIVE));
		if(focused == null) return false;

		NkVec2 cursor = context.input().mouse().pos();
		if(contains(focused.bounds() , cursor)) return true;

		//win() throws a NullPointerException when there is no popup, so the pointer is read directly and checked first
		long popup = MemoryUtil.memGetAddress(focused.popup().address() + NkPopupState.WIN);
		return popup != MemoryUtil.NULL && contains(NkWindow.create(popup).bounds() , cursor);

	}

	private static boolean contains(NkRect rect , NkVec2 point) {

		return point.x() >= rect.x() && point.x() < rect.x() + rect.w() && point.y() >= rect.y() && point.y() < rect.y() + rect.h();

	}
	
	/**
	 * Locks the application at the framerate given by {@link Engine#realtimeTargetFPS} by making the main thread wait an appropriate
	 * amount of time.
	 */
	private void realtimeFrameLockup() {

		if(realtimeMode) {
			
			long waitFor = (long) (realtimeFrameTime - frameTimer.elapsedMillis());
			//this will be true if the frame took longer than the ideal frame time, REALTIME_FRAME_TIME, in which case do not use waitFor to stop
			//the frame
			if(waitFor <= 0) return;
			
			Thread current = Thread.currentThread();
			synchronized(current) {
				
				try {
					
					current.wait(waitFor);
					
				} catch (InterruptedException e) {}
				
			}
			
		}
		
	}

	/**
	 * Allows the user to move artboards and animations around freely.
	 */
	private void runProjectFreemove() {
		
		if(currentProject != null && currentProject.freemoveMode()) { 
			
			float[] cursorWorldCoords = getCursorWorldCoords();
			renderer.post(() -> currentProject.runFreemove(cursorWorldCoords));
			
		}
		
	}
	
	/**
	 * Checks the states of controls and invokes their actions.
	 */
	private void controlEvents() {
		
		Control.updateAllControls();
		
		if(currentProject != null) {
			
			//not the best way to do this 
			if(ControlChord.NEW_ANIMATION.struck()) startNewAnimation();
			else if(ControlChord.NEW_ARTBOARD.struck()) startNewArtboard();
			if(ControlChord.NEW_NON_VISUAL_LAYER.struck()) startNewLayerType();
			if(ControlChord.NEW_VISUAL_LAYER.struck()) startNewVisualLayer();
			
		}
		
		//typing in the RHS panel's or the animation panel's filter field takes the keyboard like a dialogue does
		int numberOpenDialogues = Dialogue.numberOpenDialogues() +
			(editor.rightSidePanel().typingInFilter() || editor.animationPanel().typingInFilter() ? 1 : 0);
		
		if(!isCursorHoveringUI() && numberOpenDialogues == 0) {
			
			SCOrthographicCamera camera = display.camera();
			
			if(Control.CAMERA_UP.pressed()) camera.translate(0f , cameraMoveSpeed , 0f);			
			if(Control.CAMERA_DOWN.pressed()) camera.translate(0f , -cameraMoveSpeed , 0f);			
			if(Control.CAMERA_LEFT.pressed()) camera.translate(-cameraMoveSpeed , 0f , 0f);			
			if(Control.CAMERA_RIGHT.pressed()) camera.translate(cameraMoveSpeed , 0f , 0f);

		} 
		//try to move the animation panel view of the current frame
		else if(
			currentProject != null && 
			editor.isAnimationPanelShowing() && 
			currentProject.currentAnimation() != null && 
			numberOpenDialogues == 0
		) {
			
			if(Control.CAMERA_UP.struck()) editor.animationPanel().translate(0 , cameraMoveSpeed); 		
			if(Control.CAMERA_DOWN.struck()) editor.animationPanel().translate(0 , -cameraMoveSpeed);
			if(Control.CAMERA_LEFT.struck()) editor.animationPanel().translate(-cameraMoveSpeed , 0);
			if(Control.CAMERA_RIGHT.struck()) editor.animationPanel().translate(cameraMoveSpeed , 0);
					
		}
		
		if(Control.TOGGLE_FULLSCREEN_HOTKEY.struck()) toggleFullScreen();
		if(numberOpenDialogues == 0) Hotkey.updateHotkeys(editor);
		if(ControlChord.NEW_PROJECT.struck()) startNewProject(); 
		
	}

	/**
	 * Returns the UGC instance used by this application for communicating with the SteamAPI, or {@code null} if 
	 * {@code !Engine.isSteamInitialized()}.
	 * 
	 * @return The {@link cs.ext.steamworks.UGC UGC}.
	 */
	public UGC UGC() {

		return isSteamInitialized() ? steam.UGCAPI() : null;
		
	}
	
	/**
	 * Gets the coordinates of the cursor as world space coordinates by converting their screen space coordinates to world space.
	 * 
	 * @return The world coordinates of the cursor, where {@code getCursorWorldCoords()[0]} is the X world coordinate, and 
	 * 		   {@code getCursorWorldCoords()[1]} is the Y world coordinate.
	 */
	public float[] getCursorWorldCoords() {
		
		double[] coords = display.window().cursorPosition();
		float[] worldCoords = getCursorWorldCoords(new float[] {(float) coords[0] , (float) coords[1]});
		cursorDragManager.updateCurrentDragCoords(worldCoords);
		
		return worldCoords;
		
	}

	/**
	 * Gets the coordinates of the cursor as world space coordinates by converting their screen space coordinates to world space.
	 * 
	 * @return The world coordinates of the cursor, where {@code getCursorWorldCoords()[0]} is the X world coordinate, and 
	 * 		   {@code getCursorWorldCoords()[1]} is the Y world coordinate.
	 */
	public float[] getCursorWorldCoords(float[] screenCoords) {
		
		return screenToWorld(screenCoords[0] , screenCoords[1] , new float[2]);
		
	}

	/**
	 * Converts a point from screen space to world space through the camera, storing the world x coordinate in {@code destination[0]} and
	 * the world y coordinate in {@code destination[1]}.
	 *
	 * @param screenX x coordinate in screen space
	 * @param screenY y coordinate in screen space
	 * @param destination array of at least two floats to store the result in
	 * @return {@code destination}.
	 */
	public float[] screenToWorld(float screenX , float screenY , float[] destination) {

		synchronized(screenToWorldResult) {

			screenToWorld.screenToWorldCoords(screenX , screenY , framebufferWidth , framebufferHeight , screenToWorldResult);
			destination[0] = screenToWorldResult.x;
			destination[1] = screenToWorldResult.y;

		}

		return destination;

	}
	
	/**
	 * Gets the screen coordinates of the cursor.
	 * 
	 * @return The screen coordinates of the cursor. 
	 */
	public int[] getCursorScreenCoords() {
		
		double[] cursorPos = display.window().cursorPosition();
		return new int[] {(int)cursorPos[0] , (int)cursorPos[1]};
		
	}
	
	/**
	 * Gets the current artboard.
	 * 
	 * @return The current artboard.
	 */
	public Artboard currentArtboard() {

		return currentProject != null ? currentProject.currentArtboard() : null;
		
	}
	
	/**
	 * Returns the NanoVG.
	 * 
	 * @return The NanoVG.
	 */
	public SCNanoVG nanoVG() {
		
		return nanoVG;
		
	}
	
	/**
	 * Returns the standard renderer.
	 * 
	 * @return The standard renderer.
	 */
	public CSSSRenderer renderer() {
		
		return renderer;
		
	}
	
	/**
	 * Sets the camera's move rate.
	 * 
	 * @param moveSpeed a new move rate for the camera
	 */
	public void cameraMoveRate(final int moveSpeed) {
		
		this.cameraMoveSpeed = moveSpeed;
		
	}

	/**
	 * Returns the camera move rate.
	 * 
	 * @return The camera move rate.
	 */
	public int cameraMoveRate() {
		
		return cameraMoveSpeed;
		
	}

	/**
	 * Returns the current project.
	 * 
	 * @return The current project.
	 */
	public CSSSProject currentProject() {
		
		return currentProject;
		
	}

	/**
	 * Returns the current animation.
	 * 
	 * @return The current animation.
	 */
	public Animation currentAnimation() {
		
		if(currentProject == null || currentProject.currentAnimation() == null) return null;
		return currentProject.currentAnimation();
		
	}
	
	/**
	 * Sets the current project to {@link cs.csss.annotation.Nullable @Nullable} {@code project}. 
	 * 
	 * @param project {@code @Nullable} new current project
	 */
	public void currentProject(CSSSProject project) {
		
	 	if(currentProject != null) {

	 		editor.eventPush(new ShutDownProjectEvent(editor , currentProject));
	 		//events of the old project must not be undone or redone against the new one
	 		editor.clearEventStructures();

	 	}

		currentProject = project;
		
	}
	
	/**
	 * Returns {@code true} if the cursor is currently hovering a UI element, {@code false} otherwise.
	 * 
	 * @return {@code true} if the cursor is currently hovering a UI element, {@code false} otherwise.
	 */
	public boolean isCursorHoveringUI() {
		
		return nk_window_is_any_hovered(display.nuklear().context());
		
	}
	
	/**
	 * Returns the x position of the cursor in world space last frame.
	 * 
	 * @return X position of the cursor in world space last frame. 
	 */
	public float previousCursorX() {
		
		return cursorDragManager.previousCursorX;
		
	}

	/**
	 * Returns the y position of the cursor in world space last frame.
	 * 
	 * @return Y position of the cursor in world space last frame. 
	 */
	public float previousCursorY() {
		
		return cursorDragManager.previousCursorY;
		
	}
	
	/* UI ELEMENTS */
	
	/**
	 * Creates an UI element for creating a project.
	 */
	public void startNewProject() {
		
		NewProjectMenu newProjectMenu = new NewProjectMenu(display.nuklear());
		
		Engine.THE_TEMPORAL.onTrue(newProjectMenu::canFinish , () -> {
			
			if(newProjectMenu.get() == null) return;

			try {
				//shuts down the previous project and clears its events
				currentProject(renderer.make(() -> {
					
					CSSSProject project = new CSSSProject(
						this , 
						newProjectMenu.get() , 
						newProjectMenu.channelsPerPixel() , 
						newProjectMenu.paletteWidth() , 
						newProjectMenu.paletteHeight()
					);
					
					project.initialize();
					return project;

				}).get());
			} catch (InterruptedException | ExecutionException e) {

				e.printStackTrace();
				overrideBeginShutDown("Failed to make new project", e);
				
			}
			
		});		
		
	}

	/**
	 * Creates an UI element for creating an animation.
	 */
	public void startNewAnimation() {
		
		if(currentProject == null) return;
		NewAnimationMenu newAnimationMenu = new NewAnimationMenu(currentProject , display.nuklear());		
		Engine.THE_TEMPORAL.onTrue(newAnimationMenu::isFinished, () -> {

			//the name is null when the menu was cancelled
			String name = newAnimationMenu.get();
			if(name == null || currentProject == null) return;
			editor.eventPush(new CreateAnimationEvent(currentProject , name));

		});
		
	}

	/**
	 * Creates an UI element for creating a new visual layer.
	 */
	public void startNewVisualLayer() {
		
		if(currentProject == null) return;
		
		NewVisualLayerMenu newLayerMenu = new NewVisualLayerMenu(currentProject , display.nuklear());
		
		THE_TEMPORAL.onTrue(newLayerMenu::isFinished , () -> {
			
			if(newLayerMenu.canCreate()) currentProject.createVisualLayer(newLayerMenu.name()); 
			
		});
		
	}

	/**
	 * Creates an UI element for making a new nonvisual layer type, which every artboard gets a layer of.
	 */
	public void startNewLayerType() {

		if(currentProject == null) return;
		new LayerTypeMenu(editor , display.nuklear() , currentProject);

	}
	
	/**
	 * Creates a UI element for making a new tile set.
	 */
	public void startNewTileSet() {
		
		if(currentProject == null) return;
		CSSSProject project = currentProject;
		TileSetMenu menu = new TileSetMenu(display.nuklear() , name -> project.canNameTileSet(null , name));

		THE_TEMPORAL.onTrue(menu::closed , () -> {

			if(!menu.ableToMake || currentProject != project) return;
			editor.eventPush(new CreateTileSetEvent(project , menu.getGivenName()));

		});
	}

	/**
	 * Creates a UI element for renaming a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startRenameTileSet(TileSet tileSet) {

		if(currentProject == null || tileSet == null) return;

		CSSSProject project = currentProject;
		RenameMenu menu = new RenameMenu("Tile Set" , tileSet.name() , name -> project.canNameTileSet(tileSet , name) , display.nuklear());
		Engine.THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			//the name is null when the menu was cancelled
			String name = menu.get();
			if(name == null || currentProject != project || name.equals(tileSet.name())) return;
			editor.eventPush(new RenameTileSetEvent(project , tileSet , name));

		});

	}

	/**
	 * Creates a UI element for renaming a picker group of a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 * @param group one of its groups
	 */
	public void startRenameTileGroup(TileSet tileSet , TileGroup group) {

		if(currentProject == null || tileSet == null) return;

		CSSSProject project = currentProject;
		RenameMenu menu = new RenameMenu("Group" , group.name() , name -> {

			for(TileGroup x : tileSet.groups()) if(x != group && x.name().equals(name)) return false;
			return true;

		} , display.nuklear());

		Engine.THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			String name = menu.get();
			int index = tileSet.groups().indexOf(group);
			if(name == null || currentProject != project || index < 0 || name.equals(group.name())) return;
			List<TileGroup> groups = new ArrayList<>(tileSet.groups());
			groups.set(index , new TileGroup(name , group.columns() , group.rows() , group.entries()));
			editor.eventPush(new TileSetChangeEvent(tileSet , groups , tileSet.terrains()));

		});

	}

	/**
	 * Opens the terrain editor for a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startTerrainEditor(TileSet tileSet) {

		if(currentProject == null || tileSet == null) return;
		new TerrainEditorMenu(editor , display.nuklear() , currentProject , tileSet);

	}

	/**
	 * Opens the Export Tile Set dialogue for a tile set.
	 *
	 * @param tileSet a tile set of the current project
	 */
	public void startExportTileSet(TileSet tileSet) {

		if(currentProject == null || tileSet == null) return;
		CSSSProject project = currentProject;
		if(tileSet.numberTiles() == 0) {

			new NotificationBox("Export Tile Set" , tileSet.name() + " has no tiles to export." , display.nuklear());
			return;

		}

		ExportTileSetMenu menu = new ExportTileSetMenu(display.nuklear() , tileSet);
		THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			ExportTileSetMenu.Choices choices = menu.get();
			if(choices == null || currentProject != project) return;
			TileSetExporter exporter = new TileSetExporter(project , tileSet , choices);

			try {

				//the art is read from the artboards on the render thread
				renderer.post(exporter::gather).get();
				List<String> written = exporter.write();
				tileSet.exported(choices.setId() , choices.folder() , choices.revision() , choices.indexed());
				new LineByLineNotificationBox(display.nuklear() , "Exported " + tileSet.name() , String.join("\n" , written) , null);

			} catch(Exception e) {

				e.printStackTrace();
				Throwable cause = e.getCause() != null ? e.getCause() : e;
				new NotificationBox("Export Tile Set" , tileSet.name() + " couldn't be exported: " + cause.getMessage() , display.nuklear());

			}

		});

	}

	/**
	 * Creates a UI element for loading a tile set from a {@code .ctst} file into the current project's tile library.
	 */
	public void startLoadTileSet() {

		if(currentProject == null) return;
		CSSSProject project = currentProject;
		LoadTileSetMenu menu = new LoadTileSetMenu(display.nuklear());
		THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			String path = menu.get();
			if(path == null || currentProject != project) return;

			TileLibrary.Source source;
			net.ss.tiles.TileSet set;
			try {

				source = TileLibrary.readFromDisk(Path.of(path));
				set = CtstReader.read(source.ctst());

			} catch(IOException | RuntimeException e) {

				new NotificationBox("Load Tile Set" , path + " couldn't be read: " + e.getMessage() , display.nuklear());
				return;

			}

			if(project.tileLibrary().sets().get(set.setId()) != null) {

				new NotificationBox("Load Tile Set" , "A tile set with the set ID " + set.setId() + " is already loaded." , display.nuklear());
				return;

			}

			editor.eventPush(new LoadTileSetEvent(project , source , entry -> {

				if(entry.problems().isEmpty()) return;
				List<String> lines = new ArrayList<>(entry.problems());
				lines.add(0 , set.displayName() + " loaded, with these problems:");
				//reported from the render thread, while dialogues are made on the main thread
				THE_TEMPORAL.onTrue(() -> true , () -> new LineByLineNotificationBox(display.nuklear() , "Load Tile Set" , String.join("\n" , lines) , null));

			}));

		});

	}

	/**
	 * Unloads a tile set from the current project's tile library, unless a level uses it.
	 *
	 * @param set a loaded set
	 */
	public void startUnloadTileSet(LoadedTileSet set) {

		if(currentProject == null || set == null) return;
		TileLibrary.Entry entry = currentProject.tileLibrary().entry(set);
		if(entry == null) return;
		if(currentProject.levelsUse(set)) {

			new NotificationBox("Unload Tile Set" , "A level uses " + set.set().displayName() + ", so it can't be unloaded." , display.nuklear());
			return;

		}

		editor.eventPush(new UnloadTileSetEvent(currentProject , entry));

	}

	/**
	 * Creates a UI element for renaming a layer of a level, which sends the change to {@code sink}.
	 *
	 * @param level the level
	 * @param layer one of its map's layers
	 * @param sink where the panel's changes go
	 */
	public void startRenameLevelLayer(LevelMap level , TileLayer layer , EditSink sink) {

		if(currentProject == null) return;
		CSSSProject project = currentProject;
		int id = layer.id();
		String before = layer.name();
		RenameMenu menu = new RenameMenu("Layer" , before , _ -> true , display.nuklear());
		THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			String name = menu.get();
			if(name == null || currentProject != project || name.equals(before) || level.map().layer(id) == null) return;
			sink.submit(new EditBatch(List.of(new Edit.RenameLayer(id , before , name))));

		});

	}

	/**
	 * Creates an UI element for editing the named bits of a flags layer type.
	 *
	 * @param flags a flags layer type of the current project
	 */
	public void startEditFlagBits(NonVisualLayerPrototype flags) {

		if(currentProject == null) return;
		new LayerTypeMenu(editor , display.nuklear() , currentProject , flags);

	}

	/**
	 * Creates an UI element for making a new tag type.
	 */
	public void startNewTagType() {

		if(currentProject == null) return;
		new TagTypeMenu(display.nuklear() , currentProject);

	}

	/**
	 * Creates an UI element for making a new enumeration, or editing one.
	 *
	 * @param editing an enumeration of the current project to edit, or {@code null} to make a new one
	 */
	public void startEnumerationMenu(NVQEnumeration editing) {

		if(currentProject == null) return;
		new EnumerationMenu(editor , display.nuklear() , currentProject , editing);

	}

	/**
	 * Opens the overlap tester, unless one is open already.
	 *
	 * @param layerType the layer type both of its masks start on
	 */
	public void startOverlapTester(NonVisualLayerPrototype layerType) {

		if(currentProject == null || OverlapTesterMenu.isOpen()) return;
		new OverlapTesterMenu(editor , display.nuklear() , currentProject , layerType);

	}

	/**
	 * Opens the menu that gives a nonvisual value to every texel with art on every artboard, unless it is open already.
	 */
	public void startApplyNonVisualValue() {

		if(currentProject == null || ApplyNonVisualValueMenu.isOpen()) return;
		new ApplyNonVisualValueMenu(editor , display.nuklear() , currentProject);

	}

	/**
	 * Creates an UI element for creating an artboard.
	 */
	public void startNewArtboard() {
		
		if(currentProject == null) return;
		
		ArtboardMenu artboardMenu = new ArtboardMenu(display.nuklear() , "New Artboard");
		THE_TEMPORAL.onTrue(artboardMenu::finished , () -> {
			
			if(!artboardMenu.finishedValidly()) return;			
			editor.eventPush(new CreateArtboardEvent(currentProject , artboardMenu.width() , artboardMenu.height()));

		});
		
	}

	/**
	 * Creates an UI element for breaking the current artboard apart into many artboards, unless one is already open.
	 */
	public void startBreakApart() {

		if(currentProject == null || BreakApartMenu.isOpen()) return;
		Artboard source = currentProject.currentArtboard();
		if(source == null) return;

		new BreakApartMenu(editor , display.nuklear() , currentProject , source);

	}

	/**
	 * Creates an UI element for renaming the current artboard. The rename is an undoable event.
	 */
	public void startRenameArtboard() {

		if(currentProject == null) return;
		Artboard artboard = currentProject.currentArtboard();
		if(artboard == null) return;

		CSSSProject project = currentProject;
		RenameMenu menu = new RenameMenu("Artboard" , artboard.name() , name -> project.canRenameArtboard(artboard , name) , display.nuklear());
		Engine.THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			//the name is null when the menu was cancelled
			String name = menu.get();
			if(name == null || currentProject == null || name.equals(artboard.name())) return;
			editor.eventPush(new RenameArtboardEvent(currentProject , artboard , name));

		});

	}

	/**
	 * Creates an UI element for renaming {@code animation}. The rename is an undoable event.
	 *
	 * @param animation an animation of the current project
	 */
	public void startRenameAnimation(Animation animation) {

		if(currentProject == null || animation == null) return;

		CSSSProject project = currentProject;
		RenameMenu menu = new RenameMenu("Animation" , animation.name() , name -> project.canRenameAnimation(animation , name) , display.nuklear());
		Engine.THE_TEMPORAL.onTrue(menu::isFinished , () -> {

			//the name is null when the menu was cancelled
			String name = menu.get();
			if(name == null || currentProject != project || name.equals(animation.name())) return;
			editor.eventPush(new RenameAnimationEvent(project , animation , name));

		});

	}

	/**
	 * Creates an UI element for making text, or for editing a text note, unless one is already open.
	 *
	 * @param editing a text note of the current project to edit, or {@code null} to make new text
	 */
	public void startTextMenu(TextNote editing) {

		if(currentProject == null || TextMenu.isOpen()) return;

		if(TextRasterizer.THE_RASTERIZER.fontNames().isEmpty()) {

			editor.startDetailedNotification("No Fonts" , "No fonts were found in assets/fonts. Add a .ttf or .otf file there to use text." , () -> {});
			return;

		}

		new TextMenu(editor , display.nuklear() , currentProject , editing);

	}

	/**
	 * Creates an UI element for editing controls.
	 */
	public void startNewControlsEditor() {
		
		new ModifyControlsMenu(display.nuklear() , this);
				
	}

	/**
	 * Creates an UI element for setting stats for the checkered background.
	 */
	public void startCheckeredBackgroundSettings() {
		
		new CheckeredBackgroundSettingsMenu(editor , display.nuklear() , currentProject);
		
	}

	/**
	 * Creates an UI element for selecing any type of script if a valid Python installation was found at startup. If none was found, an error
	 * notification appears which has a link to download Python.
	 */
	public void startSelectScriptMenu(String scriptSubdirectory , Consumer<File> onComplete) {
		
		if(currentProject == null) return;		
		SelectScriptMenu script = new SelectScriptMenu(display.nuklear() , scriptSubdirectory);

		THE_TEMPORAL.onTrue(script::readyToFinish , () -> {

			File selected;
			if((selected = script.selectedScript()) == null) return;
			confirmWorkshopScript(selected , () -> onComplete.accept(selected));

		});

	}

	/**
	 * Runs {@code onApproved} if {@code script} may run: at once for a local script or a Workshop script the user already agreed to run, and
	 * otherwise once the user agrees to run it. Workshop scripts can do anything a program can, so the user is asked before one first runs,
	 * and again after each update of its item.
	 *
	 * @param script a script the user chose
	 * @param onApproved code that uses the script
	 */
	public void confirmWorkshopScript(File script , Runnable onApproved) {

		WorkshopItemIDAndInfo item = WorkshopDownloadHelper.itemFor(script);
		if(item == null) {

			onApproved.run();
			return;

		}

		String key = WorkshopTrust.key(item , script);
		if(workshopTrust.approved(key)) {

			onApproved.run();
			return;

		}

		new ConfirmationBox(
			display.nuklear() ,
			"Run " + script.getName() + "?" ,
			"This script is from the Steam Workshop. Workshop scripts can do anything a program can. Run it?" ,
			.4f ,
			.4f ,
			"Run" ,
			() -> {

				workshopTrust.approve(key);
				onApproved.run();

			} ,
			() -> {}
		);

	}
	
	/**
	 * Returns why {@code script} may not run in the command line mode, which can't ask the user, or {@code null} if it may. A local script
	 * may. A Steam Workshop script may only if the user already agreed to run this version of it in the app. The command line mode doesn't
	 * start Steam, so Workshop scripts are recognized by the folder Steam installs items in, {@code workshop\content\<app ID>\<item ID>}.
	 *
	 * @param script a script
	 * @return Why it may not run, or {@code null}.
	 */
	public String workshopScriptRefusal(File script) {

		if(!WorkshopTrust.inWorkshopFolder(script)) return null;

		String key = WorkshopTrust.keyFromInstallFolder(script , STEAM_APP_ID);
		if(key == null) return script.getName() + " is in a Steam Workshop folder, but not in one of Sprite Studio's items, so it can't be checked.";
		if(workshopTrust.approved(key)) return null;

		return
			script.getName() + " is a Steam Workshop script that hasn't been approved since it was last updated. Run it once in Sprite " +
			"Studio and agree to run it, then try again.";

	}

	/**
	 * Creates an UI element for moving an animation frame position.
	 * 
	 * @param originalIndex the original index of the animation frame  
	 */
	public void startSetAnimationFramePosition(int originalIndex) {
		
		Animation current = currentAnimation();
		
		new DetailedInputBox(
			display.nuklear() , 
			"New Position For Frame " + originalIndex , 
			"Set the new position of frame " + originalIndex + ", from 0 to " + current.numberFrames() ,
			.5f - (.15f / 2f) ,
			.5f - (.15f / 2f), 
			.15f ,
			.15f ,
			SCNuklear.DECIMAL_FILTER ,
			3 ,
			result -> {
				
				try {
					
					Integer asInt = Integer.parseInt(result);
					int size = current.numberFrames(); 
					if(asInt >= size) asInt = size - 1;
					else if (asInt < 0) asInt = 0;
					current.setFramePosition(originalIndex , asInt);

				} catch(NumberFormatException e) {
					
					sysDebugln(e);
					
				}
								
			},
			() -> {}
			
		);
		
	}
	
	/**
	 * Creates an UI element for setting the simulation frame rate during realtime mode.
	 */
	public void startSetSimulationFrameRate() {
		
		new DetailedInputBox(
			display.nuklear() , 
			"Set Simulation Frame Rate" ,
			"Currently " + realtimeTargetFPS + ". This is used for viewing animations. Set this value to the number of frames per "
			+ "second your application is targeting." ,
			.5f - (.15f / 2f) ,
			.5f - (.15f / 2f), 
			.15f ,
			.15f ,
			SCNuklear.DECIMAL_FILTER ,
			5 ,
			result -> {
			
				try {
					
					Integer asInt = Integer.parseInt(result);
					setRealtimeTargetFPS(asInt);

				} catch(NumberFormatException e) {
					
					sysDebugln(e);
					
				}
								
			} ,
			() -> {}
			
		);	
		
	}

	/**
	 * Creates an UI element for uploading a custom script to the Steam workshop.
	 */
	public void startSteamWorkshopItemUpload() {
		
		/*
		 * Item Uploading goes as follows: 
		 * 	Create a UI element to collect all the data a workshop item needs
		 * 	Call into the Steam API to create an item ID
		 * 	Set all the collected data from the UI for an update
		 * 	Update the item.
		 * 
		 * When we call into Steam to create a new workshop item, we need to wait until it returns the PublishedItemID, which we need to store.
		 * We use the ID to start an update, and all future updates, and once we are finished, we send the update to Steam. 
		 */
		
		if(!checkSteamAvailable() || refuseWhileUploading()) return;
		if(SteamWorkshopItemUploadMenu.menuOpen()) return;

		//the menu checks new names against the user's items
		getCreatedWorkshopItems();
		SteamWorkshopItemUploadMenu upload = new SteamWorkshopItemUploadMenu(display.nuklear() , steam.friendsAPI() , editor.scripts());

		THE_TEMPORAL.onTrue(upload::finished , () -> {

			if(!upload.finishedValidly() || refuseWhileUploading()) return;
			//Steam's answer to creating the item continues the upload, see WorkshopUploadHelper
			WorkshopUploadHelper.beginNewItem(UGC() , upload.item());

		});

	}

	/*
	 * Tells the user a Workshop upload is in progress and returns true if one is.
	 */
	private boolean refuseWhileUploading() {

		if(!WorkshopUploadHelper.busy()) return false;
		newNotificationBox("Item Uploading" , "A Workshop upload is in progress. Please wait until it finishes.");
		return true;

	}

	/**
	 * Opens a window showing the progress of the Workshop upload in progress. It closes itself when the upload finishes.
	 */
	public void startWorkshopUploadProgress() {

		if(!isSteamInitialized()) return;
		new WorkshopUploadProgressWindow(display.nuklear() , UGC());

	}

	/**
	 * Creates a menu for updating a workshop item and handles updating the selected item once finished.
	 */
	public void startSteamWorkshopItemUpdateMenu() {
		
		if(!checkSteamAvailable() || refuseWhileUploading()) return;

		//the menu lists the user's items from this query
		getCreatedWorkshopItems();
		SteamWorkshopItemUpdateMenu updateMenu = new SteamWorkshopItemUpdateMenu(
			display.nuklear() ,
			steam.friendsAPI() ,
			this ,
			editor.scripts()
		);

		THE_TEMPORAL.onTrue(updateMenu::readyToClose , () -> {

			if(!updateMenu.finishedValidly() || refuseWhileUploading()) return;
			WorkshopUploadHelper.beginUpdate(this , UGC() , updateMenu.item());

		});
		
	}
	
	/**
	 * Creates an UI element for moving the rank of a visual layer.
	 * 
	 * @param layer a layer to rearrange
	 */
	public void startMoveLayerRank(VisualLayer layer) {
		
		int rank = currentProject.currentArtboard().getLayerRank(layer);
		
		SCBasicInputBox input = new SCBasicInputBox(
			display.nuklear() , 
			"Input New Rank for Layer " + rank , 
			null , 
			"Accept" , 
			SCNuklear.DECIMAL_FILTER , 
			result -> {
			
				if(result.equals("")) return;
				Artboard current = currentProject.currentArtboard();
				int res = Integer.parseInt(result);
				if(res >= current.numberVisualLayers()) res = current.numberVisualLayers() - 1;
				if(res < 0) res = 0;
				
				editor.eventPush(new MoveLayerRankEvent(current , res));
		
			} , 
			4
		);
		
		final int[] windowSize = windowSize();
		input.ui.positioner.widthRatio(0.2f).heightRatio(0.15f).leftX(windowSize[0] / 2).topY(windowSize[1] / 2);
			
	}
	
	/**
	 * Creates an UI element for inputting arguments for scripts.
	 * 
	 * @param scriptName name of a script
	 * @param popupMessage optional string for the UI that 
	 * @param onFinish code to invoke on completion of the UI element
	 */
	public void startScriptArgumentInput(String scriptName , Optional<String> popupMessage , Consumer<String> onFinish) {
	
		String description = "Input arguments to " + scriptName + ". Leave spaces between arguments. ";
		if(popupMessage.isPresent()) description += popupMessage.get();
		
		new DetailedInputBox(
			display.nuklear() , 
			scriptName + " Arguments" , 
			description,
			.5f - (.33f / 2) ,
			.5f - (.22f / 2) ,
			.33f ,
			.22f ,
			SCNuklear.NO_FILTER ,
			999 ,
			onFinish , 
			() -> {}
		);
		
	}
	
	/**
	 * Creates an UI element for loading project.
	 */
	public void startLoadProject() {
		
		LoadProjectMenu menu = new LoadProjectMenu(display.nuklear());
		
		THE_TEMPORAL.onTrue(menu::readyToFinish, () -> {
			
			if(menu.get() == null || menu.get().equals("")) return;
			loadProject(menu.get() , menu.extension());
			
		});
		
	}
	
	/**
	 * Attempts to load the {@code CTSP} file named {@code projectFileName}.
	 * 
	 * @param projectFileName name of the project to load
	 * @param extension the extension of the file to load
	 */
	public void loadProject(String projectFileName , String extension) {
		
		try {

			//the project is built on the render thread, but made current here so its events are cleared on this thread
			CSSSProject loaded = switch(extension) {

				case CTSPFile.DEFAULT_FILE_EXTENSION -> {

					CTSPFile file = new CTSPFile(projectFileName);
					file.read();
					yield renderer.make(() -> new CSSSProject(this , file)).get();

				}

				case CTSP2File.FILE_EXTENSION -> {

					CTSP2File file = new CTSP2File(projectFileName);
					file.read();
					yield renderer.make(() -> new CSSSProject(this , file)).get();

				}

				case CTSP3File.FILE_EXTENSION -> {

					CTSP3File file = new CTSP3File(projectFileName);
					file.read();
					yield renderer.make(() -> new CSSSProject(this , file)).get();

				}

				default -> throw new IllegalArgumentException(extension + " is not a known project file extension.");

			};

			currentProject(loaded);
			if(loaded.loadProblem() != null) newNotificationBox("Nonvisual Data Not Loaded" , loaded.loadProblem());

		} catch (IOException | InterruptedException | ExecutionException e) {

			e.printStackTrace();
			newNotificationBox("Load Failed" , "Could not load " + projectFileName + ": " + e.getMessage());

		}

	}
	
	/**
	 * Creates a UI element for exporting a project.
	 */
	public void startExport() {
		
		if(currentProject != null) new ProjectExporterUI(this , display.nuklear() , currentProject , editor.scripts());
		
	}
	
	/**
	 * Creates an UI element for saving projects under a new name.
	 */
	public void startProjectSaveAs() {

		new DialogueInputBox(display.nuklear() , "Save As" , .4f , .4f , 999 , SCNuklear.NO_FILTER , result -> {
			
			if(result.equals("")) return;
			saveProject(result);
							
		});
		
	}

	/**
	 * Creates a UI for customizing the UI of Sprite Studio.
	 */
	public void startUICustomizer() {

		//only one can be open, and making a second would throw
		if(UICustomizer.isOpen()) return;

		UICustomizer customizer;

		if(currentTheme != null) customizer = new UICustomizer(
			display.nuklear() , 
			editor , 
			currentTheme.palette() , 
			currentTheme.windowColor()
		);		
		else customizer = new UICustomizer(display.nuklear() , editor , null , null);
		
		THE_TEMPORAL.onTrue(customizer::finished, () -> {
			
			UITheme theme = customizer.resultingTheme();
			if(theme == null) return;
			customizer.shutDown();
			
			new DetailedInputBox(
				display.nuklear() ,
				"Input Theme Name" , "Input the name of this theme." ,
				0.4f , 0.4f , 0.2f , 0.15f ,
				SCNuklear.NO_FILTER , 1024 ,
				result -> {
					
					try {
						
						new CTSS(result , theme.style() , theme.palette() , theme.windowColor()).write();
						
					} catch (IOException e) {

						e.printStackTrace();
												
					} finally {
						
						theme.shutDown();
						
					}
					
				} ,
				theme::shutDown
				
			);
			
		});
		
	}
	
	/**
	 * Creates a UI for selecting the current theme.
	 */
	public void startSelectUITheme() {
		
		ThemeSelector selector = new ThemeSelector(this , display.nuklear());
		THE_TEMPORAL.onTrue(selector::finished, () -> {
			
			CSFile selected = selector.selected();
			if(selected == null) return;
			setTheme(selected.name());
			
		});
		
	} 
	
	public void startReorderControlPoint(Artboard artboard , PointLine line , int controlPointOriginalIndex) {
		
		Objects.requireNonNull(artboard);
		Objects.requireNonNull(line);
		
		new DetailedInputBox(
			display.nuklear(), 
			"Control Point Reorder", 
			"Set the new position of control point " + controlPointOriginalIndex ,
			.5f - (.3f / 2f) ,
			.5f - (.25f / 2f) ,
			0.25f, 
			0.20f, 
			SCNuklear.DECIMAL_FILTER, 
			20, 
			input -> {
			
				try {
					
					int parse = Integer.parseInt(input);
					if(parse < 0) parse = 0;
					int numberControlPoints = line.numberControlPoints();
					if(parse >= numberControlPoints) parse = numberControlPoints - 1; 
					if(parse == controlPointOriginalIndex) return;
					editor.eventPush(new ReorderControlPointEvent(artboard , line , controlPointOriginalIndex , parse));
					
				} catch(NumberFormatException e) {}
			
			} ,
			() -> {}
		);
		
	}
	
	/**
	 * Creates a generic input box in which the caller can accept the input text when finished.
	 * 
	 * @param title title of the input box
	 * @param description description text within the input box
	 * @param filter filter for what type of characters can be input in the input box 
	 * @param maxCharacters max number of characters that can be input in the box
	 * @param onAccept code invoked when accepted 
	 * @param onCancel code invoked when cancelled
	 */
	public void startDetailedInputBox(
		String title , 
		String description , 
		NkPluginFilter filter , 
		int maxCharacters , 
		Consumer<String> onAccept , 
		Runnable onCancel
	) {
		
		float widthRatio = 0.35f;
		float heightRatio = 0.3f;
				
		new DetailedInputBox(
			display.nuklear() , 
			title,  
			description , 
			.5f - widthRatio / 2f  ,
			.5f - heightRatio / 2f ,
			widthRatio , 
			heightRatio , 
			filter , 
			maxCharacters ,
			onAccept , 
			onCancel
		);
		
	}
	
	/**
	 * Creates a new notification box which displays text to the user.
	 * 
	 * @param title title on the notification box
	 * @param message text to display to the user
	 * @param onOK code to invoke when the user presses OK
	 */
	public void startNotification(String title , String message , Runnable onOK) {

		if(cliMode) {

			noticeInCli(title , message);
			return;

		}

		new LineByLineNotificationBox(display.nuklear() , title , message ,onOK);
		
	}	
	
	/**
	 * Resets the theme to the default theme.
	 */
	public void resetThemeToDefault() {
		
		display.nuklear().context().style().set(defaultStyle);
		if(currentTheme != null) currentTheme.shutDown();
		renderer.post(() -> glClearColor(.15f , .15f , .15f , 1.0f));		
		currentTheme = null;
		
	}
	
	/**
	 * Sets the current theme of the application from the file with the given name. {@code fileName} must be the name of a file in the 
	 * {@code assets/themes/} folder.
	 * 
	 * @param fileName name of a theme
	 */
	public void setTheme(String fileName) {
		
		Objects.requireNonNull(fileName);
		if(!fileName.endsWith(CTSS.ending)) fileName += CTSS.ending;

		NkStyle style = display.nuklear().context().style();
		try {

			CTSS reader = new CTSS(fileName , style);
			reader.read();
			NkColor windowColor = reader.windowColor();
			renderer.post(() -> glClearColor(
				(float)Byte.toUnsignedInt(windowColor.r()) / 255f ,
				(float)Byte.toUnsignedInt(windowColor.g()) / 255f ,
				(float)Byte.toUnsignedInt(windowColor.b()) / 255f ,
				(float)Byte.toUnsignedInt(windowColor.a()) / 255f
			));

			if(currentTheme != null) currentTheme.shutDown();
			currentTheme = new UITheme(fileName , null , reader.colorPalette() , windowColor);
			
		} catch (FileNotFoundException e) {

			e.printStackTrace();
			style.set(defaultStyle);
			
		} catch (IOException e) {
			
			e.printStackTrace();
			style.set(defaultStyle);
			
		}
		
	}
	
	/**
	 * Creates an UI element for saving projects.
	 */
	public void saveProject() { 

		if(currentProject == null) return;
		saveProject(currentProject.name());		
		
	}
	
	/**
	 * Saves the current project under {@code name}.
	 * 
	 * @param name name for a save file
	 */
	public void saveProject(String name) {

		if(currentProject == null) return;

		try {
			
			Future<?> undoLines = renderer.post(() -> currentProject.forEachNonShallowCopiedArtboard(Artboard::withdrawAllObjects));
			
			try {

				undoLines.get();
			
			} catch (InterruptedException | ExecutionException e) {

				//shouldnt happen
				e.printStackTrace();
				
			}
			
//			new CTSPFile(currentProject, name).write();
			new CTSP3File(currentProject , name).write();

		} catch (IOException e) {

			e.printStackTrace();
			newNotificationBox("Save Failed" , "Could not save " + name + ": " + e.getMessage());

		} finally {

			//shapes and lines were removed from the artboards for saving and must come back even if saving failed
			renderer.post(() -> currentProject.forEachNonShallowCopiedArtboard(Artboard::showAllObjects));

		}
	
	}

	public void startCreateNewScript() {
		
		NewScriptMenu newMenu = new NewScriptMenu(display.nuklear());
		THE_TEMPORAL.onTrue(newMenu::finished, () -> {
			
			ScriptType x = newMenu.type();
			if(x == null) return;
			
			String scriptName = newMenu.nameInput();
			if(isReservedScriptName(scriptName)) return;

			CSFolder scripts = programRoot.getOrCreateSubdirectory("scripts").getOrCreateSubdirectory(x.associatedFolderName);
			File newScript = new File(scripts.getRealPath() + CSFolder.separator + scriptName + ".py");

			try {
				
				//a new file starts as a working script of its type, which already declares the API version
				if(newScript.createNewFile()) Files.writeString(newScript.toPath() , ScriptApi.template(x , scriptName));
				if(Desktop.isDesktopSupported()) Desktop.getDesktop().open(newScript);
				
			} catch (IOException e) {

				e.printStackTrace();
				
			}			
			
		});		
		
	}
	
	/**
	 * Begins the exit process of Sprite Studio.
	 */
	public void exit() {
		
		display.window().close();
		
	}
	
	/**
	 * Toggles on or off fullscreen mode.
	 */
	public void toggleFullScreen() {
		
		isFullScreen = !isFullScreen;
		if(isFullScreen) display.window().goBorderlessFullScreen();
		else display.window().goNonFullScreen(25 , 25 , 800 , 600);
		
	}

	/**
	 * Sets the realtime mode of the application to {@code mode}.
	 * 
	 * @param mode {@code true} if the realtime mode is to be enabled
	 */
	public void realtimeMode(boolean mode) {
		
		this.realtimeMode = mode;
		
	}	
		
	/**
	 * Returns the realtime mode of the application.
	 * 
	 * @return Realtime mode of the application.
	 */
	public boolean realtimeMode() {
		
		return realtimeMode;
		
	}
	
	/**
	 * Returns whether the mouse was pressed down on a UI element.
	 * 
	 * @return Whether the mouse was pressed down on a UI element.
	 */
	public boolean wasMousePressedOverUI() {
		
		return wasMousePressedOverUI;
		
	}

	void setRealtimeTargetFPS(int newTarget) {

		if(newTarget <= 0) return;
		realtimeTargetFPS = newTarget;
		realtimeFrameTime = 1000.0 / realtimeTargetFPS;
		
	}
	
	/**
	 * Returns the time a frame should take in realtime mode.
	 * 
	 * @return Time a frame should take in realtime mode.
	 */
	public double realtimeFrameTime() {
		
		return realtimeFrameTime;
		
	}
	
	/**
	 * Returns the amount of frames per second of the realtime mode.
	 * 
	 * @return Frames per second of the realtime mode.
	 */
	public int realtimeTargetFPS() {
		
		return realtimeTargetFPS;
		
	}
	
	/**
	 * Returns the camera.
	 * 
	 * @return The camera.
	 */
	public SCOrthographicCamera camera() {
		
		return display.camera();
		
	}
	
	private void initializeDirectories() {

		assetsRoot.seekExistingFiles();
		dataRoot.seekExistingFiles();
		programRoot.seekExistingFiles();
		exportsRoot.seekExistingFiles();
		debugRoot.seekExistingFiles();
		
	}
	
	private void openGLStateInitialize() {

		//initialization of rendering
		try {
			
			renderer.post(() -> {

				GPUMemoryViewer.initialize();
				
				CSSSProject.initializeArtboardShaders();

				glClearColor(0.15f , 0.15f , 0.15f , 1.0f);

				glEnable(GL_BLEND);
				glBlendEquation(GL_FUNC_ADD);
				glBlendFunc(GL_SRC_ALPHA , GL_ONE_MINUS_SRC_ALPHA);

			}).get();
			
		} catch (InterruptedException | ExecutionException e) {

			//shouldnt happen
			e.printStackTrace();
			overrideBeginShutDown("failed to set OpenGL state.", e);
			
		}

	}
	
	private void setOnScroll() {

		display.window().onScroll((_ , yOffset) -> {

			if(!isCursorHoveringUI()) {

				//shift or ctrl scrolling scales or rotates the selection instead of zooming, unless a dialog is open, which owns the keyboard
				boolean usedBySelection =
					Dialogue.numberOpenDialogues() == 0 &&
					editor.currentBrush() instanceof Select_AreaBrush selectArea &&
					selectArea.scroll(yOffset > 0);
				if(!usedBySelection) {

					//zoom toward the cursor by translating the camera so the world point under the cursor stays under it after zooming
					float[] before = getCursorWorldCoords();
					camera().zoom(yOffset < 0);
					float[] after = getCursorWorldCoords();
					camera().translate(after[0] - before[0] , after[1] - before[1] , 0f);

				}

			}
			else if (editor.isAnimationPanelShowing() && currentProject != null && currentProject.currentAnimation() != null) {
				
				if(editor.cursorHoveringAnimationFramePanel()) editor.animationPanel().zoom(yOffset < 0);
								
			}
			
		} , 100);
		
	}
	
	private void setOnMouseInput() {

		//this sets the wasMousePressedOverUI boolean, which stops you from clicking on a UI element, holding down, and dragging onto an 
		//artboard, causing you to color it when you probably didnt want to.
		display.window().onMouseButtonInput((button , action , _) -> {
			
			if(button == GLFW_MOUSE_BUTTON_LEFT && action == GLFW_PRESS && isCursorHoveringUI()) wasMousePressedOverUI = true;
			else if (button == GLFW_MOUSE_BUTTON_LEFT && action == GLFW_RELEASE) wasMousePressedOverUI = false;

		} , 101);
	
	}
	
	private void setOnFileDrop() {
		
		display.window().onFileDrop((files) -> {
			
			for(String x : files) {
				
				File asFile = new File(x);
				if(asFile.exists()) {
					
					if(asFile.isDirectory()) {
						
						THE_TEMPORAL.onTrue(() -> !currentlyRendering() , () -> ProjectExporterUI.registerExportLocation(x));
						
					} else {
						
						if(currentProject != null && (x.endsWith(".png") /* TODO: || x.endsWith(".jpg") */|| x.endsWith(".bmp"))) {
							
							ImageImporter.registerNewImportFilePaths(x);
							
						}
												
					}
					
				}
				
			}
			
			DroppedFileAcceptingDialogue.acceptDroppedFilePaths(files);
			
			if(currentProject != null) importSelectedFiles();
			
		} , 102);
		
	}
	
	private void setOnFramebufferResize() {

		screenToWorld = new SCWorldToScreenCoordinateConverter(display.camera());
		int[] size = display.window().framebufferSize();
		framebufferWidth = size[0];
		framebufferHeight = size[1];

		display.window().onFramebufferResize((width , height) -> {

			framebufferWidth = width;
			framebufferHeight = height;

		} , 104);

	}

	private void setOnIconify() {
		
		display.window().onIconify(isIconified -> {
			
			if(isIconified) {

				editor.hideAnimationPanel();
				editor.hideTileSetPanel();
				editor.hideLevelTilesPanel();

			}
			
		} , 103);
		
	}
	
	private void setControlCallback() {

		//sets a callback to invoke for controls to determine whether they are pressed or not.
		Control.checkPressedCallback((keyCode , isKeyboard) -> isKeyboard ? 
			display.window().isKeyPressed(keyCode) : 
			display.window().isMouseButtonPressed(keyCode)
		);

	}
	
	/**
	 * Swaps buffers.
	 */
	@RenderThreadOnly public void windowSwapBuffers() {
		
		display.window().swapBuffers();
		
	}
	
	/**
	 * Resets the viewport and background colors.
	 */
	@RenderThreadOnly public void resetViewport() {
		
		int[] framebufferSize = display.window().framebufferSize();
		glViewport(0 , 0 , framebufferSize[0] , framebufferSize[1]);
		float r = .15f , g = .15f , b = .15f , a = 1.0f;
		if(currentTheme != null) { 
			
			NkColor windowColor = currentTheme.windowColor();
			//color channels are unsigned
			r = Byte.toUnsignedInt(windowColor.r()) / 255f;
			g = Byte.toUnsignedInt(windowColor.g()) / 255f;
			b = Byte.toUnsignedInt(windowColor.b()) / 255f;
			a = Byte.toUnsignedInt(windowColor.a()) / 255f;

		}
		
		glClearColor(r , g , b , a);
		
	}
	
	/**
	 * Returns whether the renderer is currently rendering.
	 * 
	 * @return Whether the renderer is currently rendering.
	 */
	public boolean currentlyRendering() {
		
		return !renderScene.isDone();
		
	}
	
	/**
	 * Returns the window size.
	 * 
	 * @return The window size.
	 */
	public int[] windowSize() {
		
		return display.window().size();
		
	}

	/**
	 * Writes the window's width and height into {@code destination}, without allocating.
	 *
	 * @param destination array of at least two elements
	 */
	public void windowSize(int[] destination) {

		display.window().size(destination);

	}
	
	/**
	 * Asks Steam for the Workshop items the user published, the first page of up to 50. Steam's answer, handled by
	 * {@link SpriteStudioSteamWorkshopCallbacks}, stores them in {@link WorkshopUploadHelper#lastQueryForCreations()} and frees the query.
	 */
	public void getCreatedWorkshopItems() {

		if(!isSteamInitialized()) return;

	 	int accountID = steam.userAPI().getSteamID().getAccountID();
	 	int appID = SteamApplicationData.steamAppID();
		UGC ugc = steam.UGCAPI();

		try {

			UGCQuery query = ugc.createQueryUserUGCRequest(
				accountID ,
				UserUGCList.Published ,
				MatchingUGCType.Items ,
				UserUGCListSortOrder.CreationOrderDesc ,
				appID ,
				appID ,
				1
			);

			query.setReturnOnlyIDs(false);
			query.setReturnLongDescription(true);
			query.setLanguage(SteamLanguages.English);

			WorkshopUploadHelper.queryStarted();
			//released by the callback once Steam answers, since the results are read from it then
			query.send();

		} catch (BadQueryException e) {

			e.printStackTrace();
			WorkshopUploadHelper.acceptLastQueryForUGC(null);

		}

	}
	
	/**
	 * Carries out the process of importing files that have been dropped into the application.
	 */
	public void importSelectedFiles() {
		
		ImageImporter.forEachImportPath(x -> {
			
			File asFile = new File(x);
			String name = asFile.getName();
			ImageImporter importer = new ImageImporter(x , currentProject.channelsPerPixel());
			renderer.post(() -> {
				
				Artboard newArtboard = currentProject.createArtboard(name, importer.width(), importer.height() , false);
				importer.copyToArtboard(newArtboard);
				importer.shutDown();
				
			});
			
		});
		
		//will happen after all the render events are posted
		renderer.post(() -> ImageImporter.clearRegisteredImportFilePaths());
		
	}
	
	/**
	 * Creates and returns a new notification box with the given strings.
	 * 
	 * @param title title for the resulting notification box
	 * @param message message the resulting notification box will contain
	 * @return Newly created notification box, or {@code null} in the command line mode, which reports the notification to its session.
	 */
	public NotificationBox newNotificationBox(String title , String message) {

		if(cliMode) {

			noticeInCli(title , message);
			return null;

		}

		return new NotificationBox(title , message , display.nuklear());
		
	}
	
	/**
	 * Creates a notification box that forces the user to accept the steam workshop legal agreement.
	 */
	public void startWorkshopLegalAgreementPopup() {

		if(!checkSteamAvailable()) return;

		new NotificationBox(
			"Accept Workshop Legal Agreement" , 
			"You need to accept the workshop legal agreement to upload to the workshop" ,
			display.nuklear() ,
			() -> steam.friendsAPI().activateGameOverlayToWebPage(
				"https://steamcommunity.com/sharedfiles/workshoplegalagreement" , 
				OverlayToWebPageMode.Default)			
		);
		
	}
	
	/**
	 * Returns whether the application is in fullscreen mode.
	 * 
	 * @return Whether the application is in fullscreen mode.
	 */
	public boolean isFullscreen() {
		
		return isFullScreen;
		
	}
	
	/**
	 * Sets the sizes of the window.
	 * 
	 * @param width new width of the window
	 * @param height new height of the window
	 */
	public void setWindowSize(int width , int height) {
		
		display.window().size(width, height);
		
	}
	
	/**
	 * Returns the position of the window in virtual monitor space.
	 * 
	 * @return Position array of the window.
	 */
	public int[] getWindowPosition() {
		
		return display.window().position();
		
	}
	
	/**
	 * Moves the window to the given x and y coordinates in virtual monitor space. If the window would lie entirely outside every
	 * connected monitor's work area, as when it was last on a monitor that has since been disconnected, it is centered on the primary
	 * monitor's work area instead.
	 *
	 * @param x x coordiante for the top left corner of the monitor
	 * @param y y coordiante for the top left corner of the monitor
	 */
	public void setWindowPosition(int x, int y) {

		int[] size = windowSize() , frame = display.window().windowFrameSize();
		//the position is the client area's, so the title bar and borders are added to get the whole window
		int left = x - frame[0] , top = y - frame[2] , right = x + size[0] + frame[1] , bottom = y + size[1] + frame[3];
		boolean visible = false;
		long primary = glfwGetPrimaryMonitor();
		int[] primaryArea = null;
		try(MemoryStack stack = MemoryStack.stackPush()) {

			IntBuffer areaX = stack.mallocInt(1) , areaY = stack.mallocInt(1) , areaWidth = stack.mallocInt(1) , areaHeight = stack.mallocInt(1);
			PointerBuffer monitors = glfwGetMonitors();
			for(int i = 0 ; monitors != null && i < monitors.limit() ; i++) {

				long monitor = monitors.get(i);
				glfwGetMonitorWorkarea(monitor , areaX , areaY , areaWidth , areaHeight);
				int ax = areaX.get(0) , ay = areaY.get(0) , aw = areaWidth.get(0) , ah = areaHeight.get(0);
				if(left < ax + aw && right > ax && top < ay + ah && bottom > ay) visible = true;
				if(monitor == primary) primaryArea = new int[] {ax , ay , aw , ah};

			}

		}

		if(!visible && primaryArea != null) {

			//centered, but never with the title bar above the work area, so the window can always be dragged
			int width = right - left , height = bottom - top;
			left = primaryArea[0] + Math.max(0 , (primaryArea[2] - width) / 2);
			top = primaryArea[1] + Math.max(0 , (primaryArea[3] - height) / 2);
			x = left + frame[0];
			y = top + frame[2];

		}

		display.window().moveTo(x, y);

	}
	
	/**
	 * Returns the current theme loaded by the application, which can be <code>null</code>.
	 * 
	 * @return Current theme of the application.
	 */
	public UITheme currentTheme() {
		
		return currentTheme;
		
	}
	
	/**
	 * Returns the translation of the camera. 
	 * 
	 * @return Translation of the camera.
	 */
	public float[] getCameraTranslation() {
		
		float[] cameraPosition = new float[2];
		Vector3f translation = new Vector3f();
		display.camera().viewTranslation().getTranslation(translation);
		cameraPosition[0] = translation.x;
		cameraPosition[1] = translation.y;
		return cameraPosition;
		
	}
	
	private boolean initializeSteam() {

		steam = new Steamworks(STEAM_APP_ID);
		
		try {

			if(steam.restartIfNeeded()) return false;
			
		} catch (SteamException e) {

			throw new IllegalStateException(e);

		}

		if(steam.initialized()) { 
			
			SpriteStudioSteamWorkshopCallbacks ugcCallbacks = new SpriteStudioSteamWorkshopCallbacks(this);
			steam.initializeUGCAPI(ugcCallbacks);			
			steam.initializeFriendsAPI(new SpriteStudioSteamFriendsCallbacks());
			steam.initializeUserAPI(new SpriteStudioSteamUserCallbacks());
			
			ugcCallbacks.setUGC(steam.UGCAPI());
		
			sysDebugln("Number Subscribed Items" , steam.UGCAPI().getNumSubscribedItems());
			
			THE_THREADS.submit(() -> WorkshopDownloadHelper.initializeDownloads(steam.UGCAPI()));
				
		}
		
		return true;
		
	}
	
	@Override public void shutDown() {
		
		if(display == null) return;
		//with the renderer in its own thread, the last frame may still be reading the UI and the project
		awaitFrame();
		
		if(isSteamInitialized()) THE_THREADS.submit(SteamAPI::shutdown);
		//the command line mode never writes the user's settings, so it can run beside the GUI without changing them
		if(!cliMode) {

			settings2.write(this, editor);
			UICustomizer.finalShutDown();

		}
		
		debugLoggedShutDown(nanoVG::shutDown, "NanoVG");
		debugLoggedShutDown(BreakApartMenu::shutDownOpen, "Break Apart Menu");
		debugLoggedShutDown(editor::shutDown, "Editor");
		debugLoggedShutDown(workshopTrust::shutDown, "Workshop Trust");
		
		defaultStyle.free();
		if(currentTheme != null) currentTheme.shutDown();
		
		SCGLFWWindow<Integer> window = display.window();

		
		window.detachContext();
		sysDebugln("Detached render context.");
		window.attachContext();
		sysDebugln("Attached render context.");
		
		if(Select_AreaBrush.render != null) debugLoggedShutDown(() -> Select_AreaBrush.render.shutDown(), "Selecting Brush Render");
		
		//these own OpenGL objects, so they are freed on the render thread
		renderer.post(() -> debugLoggedShutDown(editor::shutDownTileThumbnails, "Tile Thumbnails"));
		renderer.post(() -> debugLoggedShutDown(editor::shutDownTerrainThumbnails, "Terrain Thumbnails"));
		if(currentProject != null) renderer.post(() -> debugLoggedShutDown(currentProject::shutDown, "Project"));
		//the shaders every project draws with outlive projects, so they go last
		renderer.post(() -> debugLoggedShutDown(CSSSProject::shutDownArtboardShaders, "Artboard Shaders"));
		
//		if(currentProject != null) {
//			
//			try {
//			
//				renderer.post(() -> debugLoggedShutDown(currentProject::shutDown, "Project")).get();
//			
//			} catch (InterruptedException | ExecutionException e) {
//
//				//shouldn't happen
//				e.printStackTrace();
//				
//			}
//			
//			renderer.shutDown();
//			
//		} else renderer.shutDown();
		
		if(!display.isFreed()) { 

			window.detachContext();
			sysDebugln("Detached context.");
			debugLoggedShutDown(display::shutDown, "Display");
						
		}
		
		//the command line mode has no UI font
		if(currentFont != null) currentFont.shutDown();
		TextRasterizer.THE_RASTERIZER.shutDown();
		if(isSteamInitialized()) steam.shutDown();
				
	}

	@Override public boolean isFreed() {
		
		return display.isFreed();
		
	}
	
	private void debugLoggedShutDown(Runnable code , String shutDownName) {
		
		sysDebugln("Shutting down " + shutDownName + "...");
		code.run();
		sysDebugln(shutDownName + " shut down.");
		
	}
	
} 