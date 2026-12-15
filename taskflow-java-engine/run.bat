@echo off
echo Compiling TaskFlow Engine...
if not exist out mkdir out
javac -d out ^
  src\com\taskflow\model\*.java ^
  src\com\taskflow\exception\*.java ^
  src\com\taskflow\repository\*.java ^
  src\com\taskflow\engine\*.java ^
  src\com\taskflow\service\*.java ^
  src\com\taskflow\api\*.java ^
  src\com\taskflow\Main.java ^
  src\com\taskflow\test\TaskFlowTest.java

if %errorlevel% neq 0 (
  echo Compilation failed! Make sure JDK 11+ is installed and javac is on PATH.
  exit /b 1
)

echo Running Unit Tests...
java -cp out com.taskflow.test.TaskFlowTest
if %errorlevel% neq 0 exit /b 1

echo.
echo Starting TaskFlow Engine (CLI + REST API at http://localhost:8080)...
java -cp out com.taskflow.Main
