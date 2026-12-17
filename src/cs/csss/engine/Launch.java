package cs.csss.engine;

import java.io.PrintStream;

/**
 * Launcher class of the application. 
 * 
 * <p>
 * 	The main method is the only method of this class and it follows the structure of 
 * 		<ol>
 * 			<li> preinitialization, </li> 
 * 			<li> initialization, </li>
 *  		<li> runtime, and </li>
 * 			<li> shut down (and static shut down) </li>
 * 		</ol>
 * 	Preinitialization consists of parsing the program arguments and executing any must-happen-first code. Initialization creates the engine
 * 	which creates and manages all resources of the application. and finally shut down, which frees resources the program is using and writes
 * 	data to files (the user settings2 file). And finally is static shut down, which frees static memory allocated by the COLDSTEEL Core 
 * 	library.
 * </p>
 */
public class Launch {

	public static void main(String[] args) {

		/*
		 * In the command line mode standard output carries only the results of commands, so programs reading it aren't confused by log
		 * lines; everything else printed, by Sprite Studio, STEEL Core or a script, goes to standard error. This happens before Engine is
		 * loaded, since its static fields start parts of STEEL Core that keep the System.out they first see. CLI_SWITCH is a constant, so
		 * reading it doesn't load Engine.
		 */
		PrintStream standardOutput = System.out;
		if(args.length > 0 && args[0].equals(Engine.CLI_SWITCH)) System.setOut(System.err);

		Engine.preinitialize(args , standardOutput);

		Engine spriteStudio;
		try {

			spriteStudio = new Engine();

		} catch(RuntimeException e) {

			if(!Engine.isCli()) throw e;
			//in the command line mode a failed start is an exit code, for whatever started Sprite Studio to see
			System.err.println("error: Sprite Studio couldn't start: " + e);
			e.printStackTrace();
			System.exit(cs.csss.cli.CliSession.EXIT_START);
			return;

		}

		spriteStudio.run();
		spriteStudio.shutDown();

		Engine.finalShutDown();

		//a log line, which the command line mode prints only with -d
		Logging.sysoutln("Closing Sprite Studio.");
		if(Engine.isCli()) System.exit(spriteStudio.exitCode());

	}

	private Launch() {}
	
}
