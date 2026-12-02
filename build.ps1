$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$sdk = $env:ANDROID_HOME
if (!$sdk) { $sdk = Join-Path ([Environment]::GetFolderPath('UserProfile')) 'AppData\Local\Android\sdk' }
$bt = Join-Path $sdk 'build-tools\36.0.0'
$platform = Join-Path $sdk 'platforms\android-35\android.jar'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
function Run($exe, [string[]]$arguments) {
    & $exe @arguments
    if ($LASTEXITCODE) { throw "$exe завершился с кодом $LASTEXITCODE" }
}
New-Item -ItemType Directory -Force build/classes,build/dex | Out-Null
$sources = @(Get-ChildItem src -Recurse -Filter *.java | ForEach-Object FullName)
Run javac (@('--release','8','-encoding','UTF-8','-cp',$platform,'-d','build/classes') + $sources)
Run jar @('cf','build/classes.jar','-C','build/classes','.')
Run "$bt/d8.bat" @('--min-api','26','--lib',$platform,'--output','build/dex','build/classes.jar')
Run "$bt/aapt2.exe" @('link','-I',$platform,'--manifest','AndroidManifest.xml','-o','build/raw.apk')
Run jar @('uf','build/raw.apk','-C','build/dex','classes.dex')
Run "$bt/zipalign.exe" @('-f','4','build/raw.apk','build/aligned.apk')
if (!(Test-Path build/debug.jks)) {
    Run keytool @('-genkeypair','-keystore','build/debug.jks','-storepass','android','-keypass','android','-alias','debug','-keyalg','RSA','-validity','3650','-dname','CN=Lab4 Debug')
}
Run "$bt/apksigner.bat" @('sign','--ks','build/debug.jks','--ks-pass','pass:android','--out','build/lab4.apk','build/aligned.apk')
Run "$bt/apksigner.bat" @('verify','build/lab4.apk')
