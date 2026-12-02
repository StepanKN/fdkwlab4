$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force build/tests | Out-Null
& "$env:JAVA_HOME/bin/javac.exe" -encoding UTF-8 -d build/tests src/edu/lab4/fx/Market.java test/edu/lab4/fx/MarketTest.java
if ($LASTEXITCODE) { exit $LASTEXITCODE }
& "$env:JAVA_HOME/bin/java.exe" -cp build/tests edu.lab4.fx.MarketTest
exit $LASTEXITCODE
