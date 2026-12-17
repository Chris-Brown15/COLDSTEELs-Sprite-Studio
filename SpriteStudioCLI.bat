@echo off
rem COLDSTEEL's Sprite Studio, command line mode. Run "SpriteStudioCLI.bat -help" for the commands.
rem
rem Commands are given as arguments, or piped in, one or more per line:  SpriteStudioCLI.bat < commands.txt
rem Sprite Studio runs from this folder, where its files are. The folder this was started from is passed with -cwd, so relative
rem paths in commands are from there.
rem
rem This must run the console java.exe, not javaw.exe, or nothing could be piped in or read back. Set SPRITE_STUDIO_JAVA to a
rem Java 25 java.exe to use one other than the java on the PATH.
rem
rem Development layout: the classes Maven or Eclipse builds in target\classes, and the dependencies, copied once into target\lib.
rem Delete target\lib after changing the dependencies, and it is copied again. A release build changes only the java line below.
setlocal
set "SPRITE_STUDIO_CALLER=%CD%"
pushd "%~dp0"

if defined SPRITE_STUDIO_JAVA (set "SPRITE_STUDIO_RUN=%SPRITE_STUDIO_JAVA%") else (set "SPRITE_STUDIO_RUN=java")

if not exist "target\lib" (
	echo Copying Sprite Studio's dependencies into target\lib, once. 1>&2
	call mvn -q dependency:copy-dependencies -DoutputDirectory=target/lib -DincludeScope=runtime 1>&2
	if errorlevel 1 (
		echo error: the dependencies couldn't be copied. Run: mvn dependency:copy-dependencies -DoutputDirectory=target/lib 1>&2
		popd
		exit /b 3
	)
)

"%SPRITE_STUDIO_RUN%" --enable-native-access=ALL-UNNAMED,org.lwjgl,org.lwjgl.glfw,org.lwjgl.opengl,org.lwjgl.stb,org.lwjgl.nuklear,org.lwjgl.openal,org.lwjgl.tinyfd,org.lwjgl.nanovg,org.lwjgl.freetype,org.lwjgl.harfbuzz,org.lwjgl.lz4,org.python.jython2.standalone --module-path "target\classes;target\lib" --add-modules ALL-MODULE-PATH -m CS_Sprite_Studio/cs.csss.engine.Launch -cli -cwd "%SPRITE_STUDIO_CALLER%\." %*
set "SPRITE_STUDIO_EXIT=%ERRORLEVEL%"
popd
exit /b %SPRITE_STUDIO_EXIT%
